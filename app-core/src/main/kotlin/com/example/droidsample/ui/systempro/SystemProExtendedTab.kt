package com.example.droidsample.ui.systempro

import android.os.Build
import android.os.ProfilingManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.SystemExtendedDiagnostics
import java.util.Locale

/**
 * Extended SystemPro tab covering SecurityStateManager, ProfilingManager,
 * PowerManager thermal/battery diagnostics, and NotificationManager bubble/DND policy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemProExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    val diagnostics = remember { SystemExtendedDiagnostics(context) }

    val security by diagnostics.securityState.collectAsStateWithLifecycle()
    val power by diagnostics.powerDiagnostics.collectAsStateWithLifecycle()
    val notification by diagnostics.notificationPolicy.collectAsStateWithLifecycle()
    val profilingResults by diagnostics.profilingResults.collectAsStateWithLifecycle()

    LaunchedEffect(diagnostics) {
        diagnostics.refreshAll()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = {
                diagnostics.refreshAll()
                onShowMessage("Refreshed extended system diagnostics")
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Refresh System Diagnostics")
        }

        // SecurityStateManager Card (API 35+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SecurityStateManager (API 35+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ApiBadge(supported = security.isSupported)
                }

                if (security.error != null) {
                    Text(
                        text = security.error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                MetricRow("Kernel Version", security.kernelVersion ?: "—")
                MetricRow("System SPL", security.systemSpl ?: "—")
                MetricRow("Vendor SPL", security.vendorSpl ?: "—")

                if (security.additionalEntries.isNotEmpty()) {
                    HorizontalDivider()
                    security.additionalEntries.forEach { (key, value) ->
                        MetricRow(key, value)
                    }
                }
            }
        }

        // ProfilingManager Card (API 35+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ProfilingManager (API 35+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ApiBadge(supported = diagnostics.isProfilingSupported)
                }

                if (!diagnostics.isProfilingSupported) {
                    Text(
                        text = "ProfilingManager requires Android 15 (API 35+). Current API: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                val heapDumpType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    ProfilingManager.PROFILING_TYPE_JAVA_HEAP_DUMP
                } else {
                    SystemExtendedDiagnostics.PROFILING_TYPE_JAVA_HEAP_DUMP
                }
                val stackSamplingType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    ProfilingManager.PROFILING_TYPE_STACK_SAMPLING
                } else {
                    SystemExtendedDiagnostics.PROFILING_TYPE_STACK_SAMPLING
                }
                val systemTraceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    ProfilingManager.PROFILING_TYPE_SYSTEM_TRACE
                } else {
                    SystemExtendedDiagnostics.PROFILING_TYPE_SYSTEM_TRACE
                }
                val heapProfileType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    ProfilingManager.PROFILING_TYPE_HEAP_PROFILE
                } else {
                    SystemExtendedDiagnostics.PROFILING_TYPE_HEAP_PROFILE
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            diagnostics.requestProfiling(heapDumpType, "heap_dump")
                                .onSuccess { onShowMessage("Requested JAVA_HEAP_DUMP") }
                                .onFailure { onShowMessage("Profiling failed: ${it.message}") }
                        },
                        enabled = diagnostics.isProfilingSupported
                    ) {
                        Text("HEAP_DUMP")
                    }

                    Button(
                        onClick = {
                            diagnostics.requestProfiling(stackSamplingType, "stack_sample")
                                .onSuccess { onShowMessage("Requested STACK_SAMPLING") }
                                .onFailure { onShowMessage("Profiling failed: ${it.message}") }
                        },
                        enabled = diagnostics.isProfilingSupported
                    ) {
                        Text("STACK_SAMPLING")
                    }

                    Button(
                        onClick = {
                            diagnostics.requestProfiling(systemTraceType, "sys_trace")
                                .onSuccess { onShowMessage("Requested SYSTEM_TRACE") }
                                .onFailure { onShowMessage("Profiling failed: ${it.message}") }
                        },
                        enabled = diagnostics.isProfilingSupported
                    ) {
                        Text("SYSTEM_TRACE")
                    }

                    FilledTonalButton(
                        onClick = {
                            diagnostics.requestProfiling(heapProfileType, "heap_profile")
                                .onSuccess { onShowMessage("Requested HEAP_PROFILE") }
                                .onFailure { onShowMessage("Profiling failed: ${it.message}") }
                        },
                        enabled = diagnostics.isProfilingSupported
                    ) {
                        Text("HEAP_PROFILE")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            diagnostics.registerForAllProfilingResults()
                                .onSuccess { onShowMessage("Registered global profiling listener") }
                                .onFailure { onShowMessage("Register failed: ${it.message}") }
                        },
                        enabled = diagnostics.isProfilingSupported,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Register Global Listener")
                    }
                    OutlinedButton(
                        onClick = {
                            diagnostics.cancelActiveProfiling()
                            onShowMessage("Cancelled active profiling request")
                        },
                        enabled = diagnostics.isProfilingSupported
                    ) {
                        Text("Cancel")
                    }
                }

                if (profilingResults.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Recent Profiling Results (${profilingResults.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    profilingResults.take(5).forEach { rec ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${rec.profilingTypeLabel} • ${rec.errorLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            if (!rec.resultFilePath.isNullOrBlank()) {
                                Text(
                                    text = "File: ${rec.resultFilePath}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!rec.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = "Message: ${rec.errorMessage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // PowerManager Extended Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "PowerManager Thermal & Battery",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                MetricRow("Interactive", power.isInteractive.toString())
                MetricRow("Power Save Mode", power.isPowerSaveMode.toString())
                MetricRow("Device Idle (Doze)", power.isDeviceIdleMode.toString())
                MetricRow("Location Power Save", power.locationPowerSaveModeLabel)
                MetricRow("Thermal Status (API 29+)", power.thermalStatusLabel)
                MetricRow(
                    "Thermal Headroom 30s (API 30+)",
                    power.thermalHeadroom30s?.let {
                        String.format(Locale.US, "%.2f", it)
                    } ?: "Unavailable"
                )
                MetricRow(
                    "Battery Discharge Prediction (API 31+)",
                    power.batteryDischargePredictionSeconds?.let { secs ->
                        val hours = secs / 3600
                        val mins = (secs % 3600) / 60
                        "${hours}h ${mins}m (${secs}s)"
                    } ?: "Unavailable"
                )
            }
        }

        // NotificationManager Extended Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "NotificationManager Bubble & DND Policy",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                MetricRow("Notifications Enabled", notification.notificationsEnabled.toString())
                MetricRow(
                    "Bubbles Allowed (API 29+)",
                    notification.bubblesAllowed?.toString() ?: "API 29+"
                )
                MetricRow("Bubble Preference (API 31+)", notification.bubblePreferenceLabel)
                MetricRow("DND Policy Access Granted", notification.policyAccessGranted.toString())
                MetricRow("Interruption Filter", notification.interruptionFilterLabel)
            }
        }
    }
}

/** Displays a label-value row for a system pro diagnostic metric. */
@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Badge indicating whether a system pro API is supported on the device. */
@Composable
private fun ApiBadge(supported: Boolean) {
    Surface(
        color = if (supported) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = if (supported) "SUPPORTED" else "UNSUPPORTED",
            style = MaterialTheme.typography.labelSmall,
            color = if (supported) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            },
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
