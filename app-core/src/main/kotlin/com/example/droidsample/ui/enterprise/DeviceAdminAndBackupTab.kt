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
import com.example.droidsample.ui.common.LabBooleanRow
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
    var postureSnapshot by remember(lab) { mutableStateOf(lab.inspectDevicePosture()) }
    var securitySnapshot by remember(lab) { mutableStateOf(lab.inspectSecurityPosture()) }
    var updateSnapshot by remember(lab) { mutableStateOf(lab.inspectUpdateAndLockTask()) }
    var restrictionsSnapshot by remember(lab) { mutableStateOf(lab.inspectRestrictions()) }
    var frpAdminSnapshot by remember(lab) { mutableStateOf(lab.inspectFrpAndAdminMetadata()) }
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
                        postureSnapshot = lab.inspectDevicePosture()
                        securitySnapshot = lab.inspectSecurityPosture()
                        updateSnapshot = lab.inspectUpdateAndLockTask()
                        restrictionsSnapshot = lab.inspectRestrictions()
                        frpAdminSnapshot = lab.inspectFrpAndAdminMetadata()
                        onShowMessage("Refreshed DevicePolicyManager & Enterprise snapshots")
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
            LabSectionCard(
                title = "Ownership, Provisioning & Attestation",
                subtitle = "Read-only DevicePolicyManager posture",
            ) {
                LabKeyValueList(
                    "Managed Profile (API 30+)" to (postureSnapshot.isManagedProfile?.toString() ?: "Restricted / Unavailable"),
                    "Org-Owned Managed Profile (API 30+)" to (postureSnapshot.isOrgOwnedWithManagedProfile?.toString() ?: "Restricted / Unavailable"),
                    "Device Financed (API 34+)" to (postureSnapshot.isDeviceFinanced?.toString() ?: "Restricted / Unavailable"),
                    "Affiliated User (API 28+)" to (postureSnapshot.isAffiliatedUser?.toString() ?: "Restricted / Unavailable"),
                    "Enrollment Specific ID (API 31+)" to (postureSnapshot.enrollmentSpecificId ?: "Restricted / Unavailable"),
                    "DPM Role Holder (API 33+)" to (postureSnapshot.dpmRoleHolderPackage ?: "None / Unavailable"),
                    "Device ID Attestation (API 28+)" to (postureSnapshot.deviceIdAttestationSupported?.toString() ?: "Unavailable"),
                    "Unique Attestation (API 30+)" to (postureSnapshot.uniqueDeviceAttestationSupported?.toString() ?: "Unavailable"),
                    monospace = true,
                )
                LabBooleanRow("Provisioning: Managed Profile", postureSnapshot.provisioningManagedProfileAllowed, trueLabel = "Allowed", falseLabel = "Not Allowed")
                LabBooleanRow("Provisioning: Managed Device", postureSnapshot.provisioningManagedDeviceAllowed, trueLabel = "Allowed", falseLabel = "Not Allowed")
                if (postureSnapshot.diagnostics.isNotEmpty()) {
                    LabCollapsibleSection(
                        title = "Posture Diagnostics",
                        badge = { LabStatusBadge("${postureSnapshot.diagnostics.size}", LabTone.WARNING) },
                    ) {
                        LabCodeBlock(postureSnapshot.diagnostics.joinToString("\n"))
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "Security Posture & MTE / Content Protection",
                subtitle = "Password complexity, USB signaling, MTE, and Wi-Fi security",
            ) {
                LabKeyValueList(
                    "Password Complexity (API 29+)" to securitySnapshot.passwordComplexityLabel,
                    "Required Complexity (API 31+)" to securitySnapshot.requiredPasswordComplexityLabel,
                    "Active Password Sufficient" to securitySnapshot.isActivePasswordSufficient.toString(),
                    "Sufficient for Device (API 31+)" to (securitySnapshot.isActivePasswordSufficientForDevice?.toString() ?: "Restricted / Unavailable"),
                    "Keyguard Disabled Features Mask" to "0x${securitySnapshot.keyguardDisabledFeaturesMask.toString(16)}",
                    "Status Bar Disabled (API 34+)" to (securitySnapshot.isStatusBarDisabled?.toString() ?: "Restricted / Unavailable"),
                    "USB Data Signaling (API 31+)" to (securitySnapshot.isUsbDataSignalingEnabled?.toString() ?: "Restricted / Unavailable"),
                    "MTE Policy Enforced (API 34+)" to (securitySnapshot.isMtePolicyEnforced?.toString() ?: "Unavailable"),
                    "MTE Policy (API 34+)" to securitySnapshot.mtePolicyLabel,
                    "Content Protection (API 35+)" to securitySnapshot.contentProtectionPolicyLabel,
                    "App Functions Policy (API 36)" to securitySnapshot.appFunctionsPolicyLabel,
                    "Min Wi-Fi Security (API 33+)" to securitySnapshot.minWifiSecurityLevelLabel,
                    monospace = true,
                )
                if (securitySnapshot.diagnostics.isNotEmpty()) {
                    LabCollapsibleSection(
                        title = "Security Posture Diagnostics",
                        badge = { LabStatusBadge("${securitySnapshot.diagnostics.size}", LabTone.WARNING) },
                    ) {
                        LabCodeBlock(securitySnapshot.diagnostics.joinToString("\n"))
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "Permitted Apps, Updates & Lock Task",
                subtitle = "System update, auto-time, nearby streaming, and network policies",
            ) {
                LabKeyValueList(
                    "Permitted Accessibility" to (updateSnapshot.permittedAccessibilityServices?.joinToString(", ")?.ifEmpty { "Empty" } ?: "All / Restricted"),
                    "Permitted Input Methods" to (updateSnapshot.permittedInputMethods?.joinToString(", ")?.ifEmpty { "Empty" } ?: "All / Restricted"),
                    "System Update Policy" to updateSnapshot.systemUpdatePolicyLabel,
                    "Pending System Update (API 26+)" to updateSnapshot.pendingSystemUpdateLabel,
                    "LockTask Features Mask (API 28+)" to (updateSnapshot.lockTaskFeaturesMask?.let { "0x${it.toString(16)}" } ?: "Restricted / Unavailable"),
                    "App LockTask Permitted" to updateSnapshot.isAppLockTaskPermitted.toString(),
                    "Auto Time Policy (API 36)" to updateSnapshot.autoTimePolicyLabel,
                    "Auto TimeZone Policy (API 36)" to updateSnapshot.autoTimeZonePolicyLabel,
                    "Nearby App Streaming (API 33+)" to updateSnapshot.nearbyAppStreamingPolicyLabel,
                    "Nearby Notif Streaming (API 33+)" to updateSnapshot.nearbyNotificationStreamingPolicyLabel,
                    "Preferential Network (API 33+)" to (updateSnapshot.preferentialNetworkEnabled?.toString() ?: "Restricted / Unavailable"),
                    "Preferential Net Configs (API 33+)" to (updateSnapshot.preferentialNetworkConfigsCount?.toString() ?: "Restricted / Unavailable"),
                    "Global User Restrictions (API 35+)" to (updateSnapshot.globalUserRestrictionsCount?.toString() ?: "Restricted / Unavailable"),
                    monospace = true,
                )
                if (updateSnapshot.diagnostics.isNotEmpty()) {
                    LabCollapsibleSection(
                        title = "Update & LockTask Diagnostics",
                        badge = { LabStatusBadge("${updateSnapshot.diagnostics.size}", LabTone.WARNING) },
                    ) {
                        LabCodeBlock(updateSnapshot.diagnostics.joinToString("\n"))
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "RestrictionsManager & Managed Config",
                subtitle = "App restrictions, per-admin bundles & manifest RestrictionEntry",
            ) {
                LabBooleanRow("Has Restrictions Provider", restrictionsSnapshot.hasRestrictionsProvider, trueLabel = "Yes", falseLabel = "No")
                LabKeyValueList(
                    "App Restrictions Keys" to restrictionsSnapshot.appRestrictionsCount.toString(),
                    "Per-Admin Bundles" to restrictionsSnapshot.perAdminBundlesCount.toString(),
                    "Manifest Restriction Entries" to restrictionsSnapshot.manifestRestrictionsCount.toString(),
                    "Local Approval Intent" to if (restrictionsSnapshot.localApprovalIntentAvailable) "Available" else "Unavailable",
                    "RestrictionsReceiver" to restrictionsSnapshot.restrictionsReceiverClass,
                    monospace = true,
                )
                if (restrictionsSnapshot.appRestrictionsSummary.isNotEmpty()) {
                    LabCodeBlock(restrictionsSnapshot.appRestrictionsSummary.joinToString("\n"), title = "App Restrictions")
                }
                if (restrictionsSnapshot.manifestRestrictionsSummary.isNotEmpty()) {
                    LabCodeBlock(restrictionsSnapshot.manifestRestrictionsSummary.joinToString("\n"), title = "Manifest Restrictions")
                }
                LabActionRow(
                    listOf(
                        LabAction("Launch Local Approval Intent", style = LabActionStyle.TONAL, enabled = restrictionsSnapshot.localApprovalIntentAvailable, onClick = {
                            val intent = lab.buildLocalApprovalIntent()
                            if (intent == null) {
                                onShowMessage("No local approval intent available on this device")
                            } else {
                                runCatching { context.startActivity(intent) }.onFailure {
                                    onShowMessage("Unable to launch approval intent: ${it.message}")
                                }
                            }
                        }),
                    ),
                )
                if (restrictionsSnapshot.diagnostics.isNotEmpty()) {
                    LabCollapsibleSection(
                        title = "Restrictions Diagnostics",
                        badge = { LabStatusBadge("${restrictionsSnapshot.diagnostics.size}", LabTone.WARNING) },
                    ) {
                        LabCodeBlock(restrictionsSnapshot.diagnostics.joinToString("\n"))
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "FRP & DeviceAdminReceiver Metadata",
                subtitle = "PersistentDataBlockManager (API 34+) & DeviceAdminReceiver constants",
            ) {
                LabKeyValueList(
                    "Factory Reset Protection (API 34+)" to "${frpAdminSnapshot.frpStatusLabel} (${frpAdminSnapshot.frpActive ?: "null"})",
                    "DeviceAdmin Metadata Key" to frpAdminSnapshot.deviceAdminMetaDataKey,
                    monospace = true,
                )
                LabCodeBlock(frpAdminSnapshot.deviceAdminActions.joinToString("\n"), title = "DeviceAdminReceiver Actions")
                if (frpAdminSnapshot.diagnostics.isNotEmpty()) {
                    LabCollapsibleSection(
                        title = "FRP Diagnostics",
                        badge = { LabStatusBadge("${frpAdminSnapshot.diagnostics.size}", LabTone.WARNING) },
                    ) {
                        LabCodeBlock(frpAdminSnapshot.diagnostics.joinToString("\n"))
                    }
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
