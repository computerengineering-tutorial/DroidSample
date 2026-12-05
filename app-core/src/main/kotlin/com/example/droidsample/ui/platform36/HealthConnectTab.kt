package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.HealthConnectLab
import com.example.droidsample.platform36.HealthConnectSdkStatus
import kotlinx.coroutines.launch

/**
 * Interactive Health Connect tab for inspecting SDK status, requesting permissions, and reading or writing steps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HealthConnectTab(
    lab: HealthConnectLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val status by lab.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var stepInput by rememberSaveable { mutableStateOf("1250") }
    var lastActionSummary by rememberSaveable { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        scope.launch {
            lab.refreshStatus()
            val msg = "Granted ${granted.size} of ${lab.requiredPermissions.size} Health Connect permissions"
            lastActionSummary = msg
            onShowMessage(msg)
        }
    }

    LaunchedEffect(lab) {
        lab.refreshStatus()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // SDK Status & Permissions Card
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
                        text = "Health Connect SDK",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SdkStatusBadge(status.sdkStatus)
                }

                Text(
                    text = "Permissions granted: ${status.grantedPermissions.size} / ${lab.requiredPermissions.size}",
                    style = MaterialTheme.typography.bodyMedium
                )

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    Text(
                        text = "Health Connect requires Android 8.0 (API 26) or higher. Current API: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (!status.isAvailable) {
                    val guidance = when (status.sdkStatus) {
                        HealthConnectSdkStatus.NOT_INSTALLED ->
                            "Health Connect provider is not installed on this device."
                        HealthConnectSdkStatus.UPDATE_REQUIRED ->
                            "Health Connect provider requires an update before reading/writing records."
                        HealthConnectSdkStatus.NOT_SUPPORTED ->
                            "Health Connect is not supported on this device."
                        HealthConnectSdkStatus.AVAILABLE -> ""
                    }
                    Text(
                        text = guidance,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                status.errorMessage?.let { err ->
                    Text(
                        text = "Error: $err",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (status.grantedPermissions.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "Granted Permissions:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    status.grantedPermissions.forEach { perm ->
                        Text(
                            text = "• ${perm.substringAfterLast('.')}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            runCatching {
                                permissionLauncher.launch(lab.requiredPermissions)
                            }.onFailure { err ->
                                onShowMessage("Unable to launch permission screen: ${err.message}")
                            }
                        },
                        enabled = status.isAvailable,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Request Permissions")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val updated = lab.refreshStatus()
                                val granted = lab.getGrantedPermissions()
                                val msg = "Refreshed (${updated.sdkStatus.name}, ${granted.size} perms)"
                                lastActionSummary = msg
                                onShowMessage(msg)
                            }
                        }
                    ) {
                        Text("Refresh")
                    }
                }
            }
        }

        // Live Telemetry & Individual Read Actions
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Live Health Telemetry",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                MetricActionRow(
                    label = "Today's Steps",
                    value = status.todaySteps?.toString() ?: "—",
                    buttonLabel = "Read Steps",
                    enabled = status.isAvailable,
                    onClick = {
                        scope.launch {
                            lab.readTodaySteps()
                                .onSuccess { steps ->
                                    lab.refreshStatus()
                                    val msg = "Today's steps: $steps"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                                .onFailure { err ->
                                    val msg = "Read steps failed: ${err.message}"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                        }
                    }
                )

                HorizontalDivider()

                MetricActionRow(
                    label = "Latest Heart Rate",
                    value = status.latestHeartRateBpm?.let { "$it bpm" } ?: "—",
                    buttonLabel = "Read HR",
                    enabled = status.isAvailable,
                    onClick = {
                        scope.launch {
                            lab.readLatestHeartRate()
                                .onSuccess { bpm ->
                                    lab.refreshStatus()
                                    val msg = bpm?.let { "Latest heart rate: $it bpm" }
                                        ?: "No heart rate samples in last 7 days"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                                .onFailure { err ->
                                    val msg = "Read HR failed: ${err.message}"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                        }
                    }
                )

                HorizontalDivider()

                MetricActionRow(
                    label = "Recent Sleep (24h)",
                    value = status.sleepMinutes?.let { "$it min" } ?: "—",
                    buttonLabel = "Read Sleep",
                    enabled = status.isAvailable,
                    onClick = {
                        scope.launch {
                            lab.readRecentSleepMinutes()
                                .onSuccess { mins ->
                                    lab.refreshStatus()
                                    val msg = "Recent sleep: $mins minutes"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                                .onFailure { err ->
                                    val msg = "Read sleep failed: ${err.message}"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                        }
                    }
                )
            }
        }

        // Write Sample Steps Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Write Sample Steps Record",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Inserts a manual StepsRecord over the last 15 minutes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("500", "1250", "2500", "5000").forEach { preset ->
                        AssistChip(
                            onClick = { stepInput = preset },
                            label = { Text("+$preset") }
                        )
                    }
                }

                OutlinedTextField(
                    value = stepInput,
                    onValueChange = { stepInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Step count") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                FilledTonalButton(
                    onClick = {
                        val count = stepInput.toLongOrNull() ?: 0L
                        scope.launch {
                            lab.insertSampleSteps(count)
                                .onSuccess {
                                    lab.refreshStatus()
                                    val msg = "Inserted $count steps"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                                .onFailure { err ->
                                    val msg = "Insert failed: ${err.message}"
                                    lastActionSummary = msg
                                    onShowMessage(msg)
                                }
                        }
                    },
                    enabled = status.isAvailable,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Insert Sample Steps")
                }
            }
        }

        lastActionSummary?.let { summary ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Last action: $summary",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/**
 * Renders a status badge for the given [HealthConnectSdkStatus].
 */
@Composable
private fun SdkStatusBadge(sdkStatus: HealthConnectSdkStatus) {
    val (containerColor, contentColor) = when (sdkStatus) {
        HealthConnectSdkStatus.AVAILABLE ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        HealthConnectSdkStatus.UPDATE_REQUIRED ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        HealthConnectSdkStatus.NOT_INSTALLED,
        HealthConnectSdkStatus.NOT_SUPPORTED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = sdkStatus.name,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Row displaying a metric label and value alongside an action button.
 */
@Composable
private fun MetricActionRow(
    label: String,
    value: String,
    buttonLabel: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        OutlinedButton(
            onClick = onClick,
            enabled = enabled
        ) {
            Text(buttonLabel)
        }
    }
}
