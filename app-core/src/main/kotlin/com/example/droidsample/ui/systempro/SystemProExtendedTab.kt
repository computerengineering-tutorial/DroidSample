package com.example.droidsample.ui.systempro

import android.os.Build
import android.os.ProfilingManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.SystemExtendedDiagnostics
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Descriptor for a `ProfilingManager` capture action button.
 *
 * @property label Button caption.
 * @property type Profiling type constant.
 * @property tag Short file tag passed to [SystemExtendedDiagnostics.requestProfiling].
 * @property style Visual button style.
 */
private data class ProfilingActionSpec(
    val label: String,
    val type: Int,
    val tag: String,
    val style: LabActionStyle = LabActionStyle.FILLED,
)

/**
 * Extended SystemPro tab covering `SecurityStateManager`, `ProfilingManager`,
 * `PowerManager` thermal/battery diagnostics, and `NotificationManager` bubble/DND policy.
 */
@Composable
fun SystemProExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val diagnostics = remember { SystemExtendedDiagnostics(context) }

    val security by diagnostics.securityState.collectAsStateWithLifecycle()
    val power by diagnostics.powerDiagnostics.collectAsStateWithLifecycle()
    val notification by diagnostics.notificationPolicy.collectAsStateWithLifecycle()
    val profilingResults by diagnostics.profilingResults.collectAsStateWithLifecycle()

    LaunchedEffect(diagnostics) { diagnostics.refreshAll() }

    val profilingSpecs = remember {
        val isApi35 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        listOf(
            ProfilingActionSpec(
                label = "HEAP_DUMP",
                type = if (isApi35) ProfilingManager.PROFILING_TYPE_JAVA_HEAP_DUMP else SystemExtendedDiagnostics.PROFILING_TYPE_JAVA_HEAP_DUMP,
                tag = "heap_dump",
            ),
            ProfilingActionSpec(
                label = "STACK_SAMPLING",
                type = if (isApi35) ProfilingManager.PROFILING_TYPE_STACK_SAMPLING else SystemExtendedDiagnostics.PROFILING_TYPE_STACK_SAMPLING,
                tag = "stack_sample",
            ),
            ProfilingActionSpec(
                label = "SYSTEM_TRACE",
                type = if (isApi35) ProfilingManager.PROFILING_TYPE_SYSTEM_TRACE else SystemExtendedDiagnostics.PROFILING_TYPE_SYSTEM_TRACE,
                tag = "sys_trace",
            ),
            ProfilingActionSpec(
                label = "HEAP_PROFILE",
                type = if (isApi35) ProfilingManager.PROFILING_TYPE_HEAP_PROFILE else SystemExtendedDiagnostics.PROFILING_TYPE_HEAP_PROFILE,
                tag = "heap_profile",
                style = LabActionStyle.TONAL,
            ),
        )
    }

    LabScrollPage(modifier = modifier) {
        LabQuickActions(
            "Refresh System Diagnostics" to {
                diagnostics.refreshAll()
                onShowMessage("Refreshed extended system diagnostics")
            },
            style = LabActionStyle.OUTLINED,
        )

        LabSectionCard(
            title = "SecurityStateManager (API 35+)",
            badge = {
                LabStatusBadge(
                    text = if (security.isSupported) "SUPPORTED" else "UNSUPPORTED",
                    tone = if (security.isSupported) LabTone.SUCCESS else LabTone.ERROR,
                )
            },
        ) {
            security.error?.let { LabBanner(message = it, tone = LabTone.ERROR) }
            LabKeyValueList(
                "Kernel Version" to (security.kernelVersion ?: "—"),
                "System SPL" to (security.systemSpl ?: "—"),
                "Vendor SPL" to (security.vendorSpl ?: "—"),
            )
            if (security.additionalEntries.isNotEmpty()) {
                HorizontalDivider()
                LabKeyValueList(items = security.additionalEntries.entries.map { it.key to it.value })
            }
        }

        LabSectionCard(
            title = "ProfilingManager (API 35+)",
            badge = {
                LabStatusBadge(
                    text = if (diagnostics.isProfilingSupported) "SUPPORTED" else "UNSUPPORTED",
                    tone = if (diagnostics.isProfilingSupported) LabTone.SUCCESS else LabTone.ERROR,
                )
            },
        ) {
            if (!diagnostics.isProfilingSupported) {
                LabBanner(
                    message = "ProfilingManager requires Android 15 (API 35+). Current API: ${Build.VERSION.SDK_INT}.",
                    tone = LabTone.WARNING,
                )
            }
            LabActionRow(
                actions = profilingSpecs.map { spec ->
                    LabAction(
                        label = spec.label,
                        onClick = {
                            val msg = diagnostics.requestProfiling(spec.type, spec.tag).fold(
                                onSuccess = { "Requested ${spec.label}" },
                                onFailure = { "Profiling failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        },
                        style = spec.style,
                        enabled = diagnostics.isProfilingSupported,
                    )
                },
            )
            LabActionRow(
                actions = listOf(
                    LabAction(
                        label = "Register Global Listener",
                        onClick = {
                            val msg = diagnostics.registerForAllProfilingResults().fold(
                                onSuccess = { "Registered global profiling listener" },
                                onFailure = { "Register failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = diagnostics.isProfilingSupported,
                    ),
                    LabAction(
                        label = "Unregister Listener",
                        onClick = {
                            val msg = diagnostics.unregisterForAllProfilingResults().fold(
                                onSuccess = { "Unregistered global profiling listener" },
                                onFailure = { "Unregister failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = diagnostics.isProfilingSupported,
                    ),
                    LabAction(
                        label = "Cancel",
                        onClick = {
                            diagnostics.cancelActiveProfiling()
                            onShowMessage("Cancelled active profiling request")
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = diagnostics.isProfilingSupported,
                    ),
                ),
            )
            LabActionRow(
                actions = listOf(
                    LabAction(
                        label = "Add Triggers (API 36)",
                        onClick = {
                            val msg = diagnostics.addDefaultProfilingTriggers().fold(
                                onSuccess = { "Added ANR + FULLY_DRAWN triggers" },
                                onFailure = { "Add triggers failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        },
                        style = LabActionStyle.TONAL,
                        enabled = diagnostics.isProfilingTriggersSupported,
                    ),
                    LabAction(
                        label = "Remove ANR Trigger",
                        onClick = {
                            val type = if (Build.VERSION.SDK_INT >= 36) {
                                android.os.ProfilingTrigger.TRIGGER_TYPE_ANR
                            } else {
                                2
                            }
                            val msg = diagnostics.removeProfilingTriggerByType(type).fold(
                                onSuccess = { "Removed ANR trigger" },
                                onFailure = { "Remove trigger failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = diagnostics.isProfilingTriggersSupported,
                    ),
                    LabAction(
                        label = "Clear Triggers",
                        onClick = {
                            val msg = diagnostics.clearProfilingTriggers().fold(
                                onSuccess = { "Cleared all profiling triggers" },
                                onFailure = { "Clear triggers failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = diagnostics.isProfilingTriggersSupported,
                    ),
                ),
            )
            if (profilingResults.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Recent Profiling Results (${profilingResults.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                profilingResults.take(5).forEach { rec ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${rec.profilingTypeLabel} (${rec.profilingType}) • ${rec.errorLabel} • trigger=${rec.triggerTypeLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Time: ${LabFormatters.formatTimestamp(rec.timestampMs, withDate = true)} • Tag: ${rec.tag ?: "none"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!rec.resultFilePath.isNullOrBlank()) {
                            Text("File: ${rec.resultFilePath}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!rec.errorMessage.isNullOrBlank()) {
                            Text("Message: ${rec.errorMessage}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        LabInfoSection(
            "PowerManager Thermal & Battery",
            "Interactive" to power.isInteractive.toString(),
            "Power Save Mode" to power.isPowerSaveMode.toString(),
            "Device Idle (Doze)" to power.isDeviceIdleMode.toString(),
            "Location Power Save" to power.locationPowerSaveModeLabel,
            "Thermal Status (API 29+)" to "${power.thermalStatusLabel} (${power.thermalStatus ?: "N/A"})",
            "Thermal Headroom 30s (API 30+)" to (power.thermalHeadroom30s?.let { String.format(Locale.US, "%.2f", it) } ?: "Unavailable"),
            "Battery Discharge Prediction (API 31+)" to (power.batteryDischargePredictionSeconds?.let { secs ->
                "${secs / 3600}h ${(secs % 3600) / 60}m (${secs}s)"
            } ?: "Unavailable"),
        )

        LabInfoSection(
            "NotificationManager Bubble & DND Policy",
            "Notifications Enabled" to notification.notificationsEnabled.toString(),
            "Bubbles Allowed (API 29+)" to (notification.bubblesAllowed?.toString() ?: "API 29+"),
            "Bubble Preference (API 31+)" to notification.bubblePreferenceLabel,
            "DND Policy Access Granted" to notification.policyAccessGranted.toString(),
            "Interruption Filter" to "${notification.interruptionFilterLabel} (${notification.interruptionFilter})",
        )
    }
}
