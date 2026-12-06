package com.example.droidsample.ui.enterprise

import android.content.ActivityNotFoundException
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.enterprise.BackupSnapshot
import com.example.droidsample.enterprise.DevicePolicySnapshot
import com.example.droidsample.enterprise.EnterpriseAndBackupLab

/**
 * Tab displaying [android.app.admin.DevicePolicyManager] device encryption, active admins,
 * ownership, and policy flags alongside [android.app.backup.BackupManager] controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceAdminAndBackupTab(
    lab: EnterpriseAndBackupLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var policySnapshot by remember(lab) { mutableStateOf(lab.inspectDevicePolicy()) }
    var backupSnapshot by remember { mutableStateOf(BackupSnapshot()) }
    var serialInput by remember { mutableStateOf("0") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section 1: Storage Encryption & Ownership
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "DevicePolicyManager Status",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(
                        onClick = {
                            policySnapshot = lab.inspectDevicePolicy()
                            onShowMessage("Refreshed DevicePolicyManager snapshot")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh policy snapshot"
                        )
                    }
                }

                PolicyMetricRow(
                    label = "Storage Encryption",
                    value = "${policySnapshot.encryptionStatusLabel} (${policySnapshot.encryptionStatus})"
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OwnershipChip(
                        label = "Device Owner",
                        active = policySnapshot.isDeviceOwner
                    )
                    OwnershipChip(
                        label = "Profile Owner",
                        active = policySnapshot.isProfileOwner
                    )
                    AssistChip(
                        onClick = {},
                        label = {
                            Text("Active Admins: ${policySnapshot.activeAdmins.size}")
                        }
                    )
                }

                if (policySnapshot.activeAdmins.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Active Device Admins",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    policySnapshot.activeAdmins.forEach { admin ->
                        Text(
                            text = "• $admin",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    Text(
                        text = "No active device admins registered on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = {
                        val intent = lab.buildAddDeviceAdminIntent()
                        try {
                            context.startActivity(intent)
                        } catch (e: ActivityNotFoundException) {
                            onShowMessage("No Device Admin activity handler found: ${e.message}")
                        } catch (e: Exception) {
                            onShowMessage("Unable to launch Device Admin prompt: ${e.message}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Launch ACTION_ADD_DEVICE_ADMIN Intent")
                }
            }
        }

        // Section 2: Security & Device Policy Flags
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Policy & Restriction Flags",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                PolicyMetricRow("Password Quality", policySnapshot.passwordQualityLabel)
                PolicyMetricRow(
                    "Min Password Length",
                    policySnapshot.passwordMinimumLength.toString()
                )
                PolicyMetricRow(
                    "Max Failed Passwords for Wipe",
                    policySnapshot.maxFailedPasswordsForWipe.toString()
                )
                PolicyMetricRow(
                    "Max Time To Lock",
                    "${policySnapshot.maxTimeToLockMs} ms"
                )
                PolicyMetricRow(
                    "Camera Disabled",
                    policySnapshot.cameraDisabled.toString()
                )
                PolicyMetricRow(
                    "Screen Capture Disabled",
                    policySnapshot.screenCaptureDisabled.toString()
                )
                PolicyMetricRow(
                    "Auto Time Enabled (API 30+)",
                    policySnapshot.autoTimeEnabled?.toString() ?: "Restricted / Unavailable"
                )
                PolicyMetricRow(
                    "Compliance Ack Required (API 31+)",
                    policySnapshot.complianceAcknowledgementRequired?.toString()
                        ?: "Restricted / Unavailable"
                )

                if (policySnapshot.diagnostics.isNotEmpty()) {
                    DiagnosticsBanner(
                        title = "DevicePolicy Diagnostics",
                        messages = policySnapshot.diagnostics
                    )
                }
            }
        }

        // Section 3: BackupManager Controls
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "BackupManager Controls",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val result = lab.triggerDataChanged()
                            val msg = result.getOrElse { "Error: ${it.message}" }
                            backupSnapshot = backupSnapshot.copy(lastDataChangedResult = msg)
                            onShowMessage(msg)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("dataChanged()")
                    }

                    FilledTonalButton(
                        onClick = {
                            val result = lab.triggerPackageDataChanged()
                            val msg = result.getOrElse { "Error: ${it.message}" }
                            backupSnapshot = backupSnapshot.copy(lastPackageDataChangedResult = msg)
                            onShowMessage(msg)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("dataChanged(pkg)")
                    }
                }

                Text(
                    text = "Instance: ${backupSnapshot.lastDataChangedResult}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Static: ${backupSnapshot.lastPackageDataChangedResult}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Text(
                    text = "Ancestral Serial User Lookup (API 29+)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = serialInput,
                        onValueChange = { serialInput = it },
                        label = { Text("Ancestral Serial") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val parsed = serialInput.trim().toLongOrNull()
                            if (parsed == null) {
                                onShowMessage("Enter a valid numeric serial")
                                return@OutlinedButton
                            }
                            val result = lab.queryUserForAncestralSerial(parsed)
                            val msg = result.getOrElse {
                                "${it.javaClass.simpleName}: ${it.message}"
                            }
                            backupSnapshot = backupSnapshot.copy(ancestralUserHandleResult = msg)
                            onShowMessage(msg)
                        }
                    ) {
                        Text("Query")
                    }
                }

                Text(
                    text = backupSnapshot.ancestralUserHandleResult,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )

                HorizontalDivider()

                OutlinedButton(
                    onClick = {
                        val logs = mutableListOf<String>()
                        val result = lab.requestBackupRestore { event ->
                            logs += event
                            backupSnapshot = backupSnapshot.copy(restoreObserverLog = logs.toList())
                        }
                        result.onFailure { error ->
                            logs += "${error.javaClass.simpleName}: ${error.message}"
                            backupSnapshot = backupSnapshot.copy(restoreObserverLog = logs.toList())
                            onShowMessage("requestRestore: ${error.javaClass.simpleName}")
                        }.onSuccess { status ->
                            onShowMessage("requestRestore returned $status")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Request Restore (RestoreObserver)")
                }

                if (backupSnapshot.restoreObserverLog.isNotEmpty()) {
                    DiagnosticsBanner(
                        title = "RestoreObserver Log",
                        messages = backupSnapshot.restoreObserverLog
                    )
                }
            }
        }
    }
}

/** Status chip indicating whether a device ownership role is active. */
@Composable
private fun OwnershipChip(label: String, active: Boolean) {
    AssistChip(
        onClick = {},
        leadingIcon = {
            Icon(
                imageVector = if (active) Icons.Default.CheckCircle else Icons.Default.Info,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        label = { Text("$label: ${if (active) "Yes" else "No"}") }
    )
}

/** Displays a label-value row for a device policy or backup metric. */
@Composable
internal fun PolicyMetricRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Outlined banner card listing diagnostic or observer log messages. */
@Composable
internal fun DiagnosticsBanner(
    title: String,
    messages: List<String>,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            messages.forEach { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
