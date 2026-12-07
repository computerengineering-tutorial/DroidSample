package com.example.droidsample.ui.enterprise

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.enterprise.BackupSnapshot
import com.example.droidsample.enterprise.EnterpriseAndBackupLab
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab displaying [android.app.admin.DevicePolicyManager] device encryption, active admins,
 * ownership, and policy flags alongside [android.app.backup.BackupManager] controls.
 */
@Composable
fun DeviceAdminAndBackupTab(
    lab: EnterpriseAndBackupLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var policySnapshot by remember(lab) { mutableStateOf(lab.inspectDevicePolicy()) }
    var backupSnapshot by remember { mutableStateOf(BackupSnapshot()) }
    var serialInput by remember { mutableStateOf("0") }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "DevicePolicyManager Status",
                icon = Icons.Default.Lock,
                columns = 2,
                headerAction = {
                    IconButton(onClick = {
                        policySnapshot = lab.inspectDevicePolicy()
                        onShowMessage("Refreshed DevicePolicyManager snapshot")
                    }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh policy snapshot") }
                },
                metrics = listOf(
                    LabMetric("Encryption", policySnapshot.encryptionStatusLabel, tone = LabTone.INFO),
                    LabMetric("Active Admins", "${policySnapshot.activeAdmins.size}", tone = if (policySnapshot.activeAdmins.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Device Owner", if (policySnapshot.isDeviceOwner) "Yes" else "No", tone = if (policySnapshot.isDeviceOwner) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Profile Owner", if (policySnapshot.isProfileOwner) "Yes" else "No", tone = if (policySnapshot.isProfileOwner) LabTone.SUCCESS else LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(title = "Device Admins & Provisioning") {
                LabKeyValueRow("Storage Encryption", "${policySnapshot.encryptionStatusLabel} (${policySnapshot.encryptionStatus})", monospace = true)
                if (policySnapshot.activeAdmins.isNotEmpty()) {
                    LabCodeBlock(policySnapshot.activeAdmins.joinToString("\n"), title = "Active Device Admins")
                } else {
                    LabBanner("No active device admins registered on this device.", tone = LabTone.NEUTRAL)
                }
                LabActionRow(
                    listOf(
                        LabAction("Launch ACTION_ADD_DEVICE_ADMIN Intent", style = LabActionStyle.TONAL, onClick = {
                            val intent = lab.buildAddDeviceAdminIntent()
                            try {
                                context.startActivity(intent)
                            } catch (e: ActivityNotFoundException) {
                                onShowMessage("No Device Admin activity handler found: ${e.message}")
                            } catch (e: Exception) {
                                onShowMessage("Unable to launch Device Admin prompt: ${e.message}")
                            }
                        }),
                    ),
                )
            }
        }

        item {
            LabInfoSection(
                "Policy & Restriction Flags",
                "Password Quality" to policySnapshot.passwordQualityLabel,
                "Min Password Length" to policySnapshot.passwordMinimumLength.toString(),
                "Max Failed Passwords for Wipe" to policySnapshot.maxFailedPasswordsForWipe.toString(),
                "Max Time To Lock" to "${policySnapshot.maxTimeToLockMs} ms",
                "Camera Disabled" to policySnapshot.cameraDisabled.toString(),
                "Screen Capture Disabled" to policySnapshot.screenCaptureDisabled.toString(),
                "Auto Time Enabled (API 30+)" to (policySnapshot.autoTimeEnabled?.toString() ?: "Restricted / Unavailable"),
                "Compliance Ack Required (API 31+)" to (policySnapshot.complianceAcknowledgementRequired?.toString() ?: "Restricted / Unavailable"),
                monospace = true,
            )
        }

        if (policySnapshot.diagnostics.isNotEmpty()) {
            item {
                LabCollapsibleSection(
                    title = "DevicePolicy Diagnostics",
                    badge = { LabStatusBadge("${policySnapshot.diagnostics.size}", LabTone.WARNING) },
                ) {
                    LabCodeBlock(policySnapshot.diagnostics.joinToString("\n"))
                }
            }
        }

        item {
            LabSectionCard(title = "BackupManager Controls") {
                LabActionRow(
                    listOf(
                        LabAction("dataChanged()", onClick = {
                            val msg = lab.triggerDataChanged().getOrElse { "Error: ${it.message}" }
                            backupSnapshot = backupSnapshot.copy(lastDataChangedResult = msg)
                            onShowMessage(msg)
                        }),
                        LabAction("dataChanged(pkg)", style = LabActionStyle.TONAL, onClick = {
                            val msg = lab.triggerPackageDataChanged().getOrElse { "Error: ${it.message}" }
                            backupSnapshot = backupSnapshot.copy(lastPackageDataChangedResult = msg)
                            onShowMessage(msg)
                        }),
                    ),
                )
                LabKeyValueList(
                    "Instance" to backupSnapshot.lastDataChangedResult,
                    "Static" to backupSnapshot.lastPackageDataChangedResult,
                    monospace = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LabTextField(
                        value = serialInput,
                        onValueChange = { serialInput = it },
                        label = "Ancestral Serial (API 29+)",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = {
                        val parsed = serialInput.trim().toLongOrNull()
                        if (parsed == null) {
                            onShowMessage("Enter a valid numeric serial")
                            return@OutlinedButton
                        }
                        val msg = lab.queryUserForAncestralSerial(parsed).getOrElse { "${it.javaClass.simpleName}: ${it.message}" }
                        backupSnapshot = backupSnapshot.copy(ancestralUserHandleResult = msg)
                        onShowMessage(msg)
                    }) { Text("Query") }
                }
                LabKeyValueRow("Ancestral User Result", backupSnapshot.ancestralUserHandleResult, monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Request Restore (RestoreObserver)", style = LabActionStyle.OUTLINED, onClick = {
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
                        }),
                    ),
                )
                if (backupSnapshot.restoreObserverLog.isNotEmpty()) {
                    LabCodeBlock(backupSnapshot.restoreObserverLog.joinToString("\n"), title = "RestoreObserver Log")
                }
            }
        }
    }
}
