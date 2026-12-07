package com.example.droidsample.ui.storage

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.droidsample.storage.PermissionRoleManager
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Displays biometric authentication status, runtime permissions, special app access, and system
 * roles with interactive request actions.
 */
@Composable
fun PermissionsRoleView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val manager = remember { PermissionRoleManager(context) }

    var permissionsList by remember { mutableStateOf(manager.getPermissionsMatrix()) }
    var specialAccessList by remember { mutableStateOf(manager.getSpecialAppAccess()) }
    var rolesList by remember { mutableStateOf(manager.getRoles()) }
    var biometricStatus by remember { mutableStateOf(manager.checkBiometricStatus()) }
    var biometricResultMsg by remember { mutableStateOf<String?>(null) }

    val reloadAll = {
        permissionsList = manager.getPermissionsMatrix()
        specialAccessList = manager.getSpecialAppAccess()
        rolesList = manager.getRoles()
        biometricStatus = manager.checkBiometricStatus()
    }

    val singlePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reloadAll() }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { reloadAll() }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Biometric Security",
                subtitle = biometricStatus.message,
                icon = Icons.Default.Fingerprint,
                badge = { LabStatusBadge(if (biometricStatus.isAvailable) "Ready" else "Unavailable", if (biometricStatus.isAvailable) LabTone.SUCCESS else LabTone.ERROR) },
            ) {
                LabKeyValueRow(
                    label = "Auth Status Code",
                    value = biometricStatus.canAuthenticateCode.toString(),
                    monospace = true,
                )
                biometricResultMsg?.let { LabBanner(message = "Result: $it", tone = LabTone.INFO) }
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Test Biometric Prompt",
                            icon = Icons.Default.Fingerprint,
                            enabled = biometricStatus.isAvailable,
                            onClick = {
                                val activity = context as? FragmentActivity
                                if (activity != null) {
                                    manager.authenticateWithBiometrics(
                                        activity = activity,
                                        onSuccess = { biometricResultMsg = "Biometric Authentication Succeeded!" },
                                        onError = { code, err -> biometricResultMsg = "Error ($code): $err" },
                                        onFailed = { biometricResultMsg = "Biometric validation failed." },
                                    )
                                } else {
                                    Toast.makeText(context, "Activity must inherit from FragmentActivity", Toast.LENGTH_SHORT).show()
                                }
                            },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Special App Access Settings", icon = Icons.Default.Security) {
                specialAccessList.forEachIndexed { idx, item ->
                    ActionStatusRow(
                        title = item.title,
                        subtitle = item.description,
                        granted = item.isGranted,
                        grantedLabel = "Allowed",
                        actionLabel = "Enable",
                        outlinedAction = true,
                        onAction = {
                            try {
                                val intent = Intent(item.settingsAction).apply {
                                    if (item.settingsUri != null) data = item.settingsUri
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    },
                                )
                            }
                        },
                    )
                    if (idx < specialAccessList.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }
            }
        }

        if (rolesList.isNotEmpty()) {
            item {
                LabSectionCard(title = "System Roles (RoleManager)", icon = Icons.Default.SupervisorAccount) {
                    rolesList.forEachIndexed { idx, role ->
                        ActionStatusRow(
                            title = role.displayName,
                            subtitle = "Role: ${role.roleName}",
                            granted = role.isHeld,
                            grantedLabel = "Held",
                            actionLabel = if (role.isAvailable) "Request" else null,
                            onAction = {
                                val intent = manager.createRequestRoleIntent(role.roleName)
                                if (intent != null) {
                                    roleLauncher.launch(intent)
                                } else {
                                    Toast.makeText(context, "Role request not available", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        if (idx < rolesList.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Runtime Dangerous Permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = reloadAll) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
            }
        }

        items(permissionsList, key = { it.permission }) { perm ->
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(perm.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(perm.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "SDK Range: API ${perm.minSdk}–${perm.maxSdk?.toString() ?: "Latest"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (perm.isGranted) {
                        LabStatusBadge("Granted", LabTone.SUCCESS)
                    } else {
                        FilledTonalButton(onClick = { singlePermLauncher.launch(perm.permission) }) { Text("Allow") }
                    }
                }
            }
        }
    }
}

/**
 * Shared row displaying a capability [title], [subtitle], and either a granted badge or action button.
 */
@Composable
private fun ActionStatusRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    grantedLabel: String,
    actionLabel: String?,
    onAction: () -> Unit,
    outlinedAction: Boolean = false,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        when {
            granted -> LabStatusBadge(grantedLabel, LabTone.SUCCESS)
            actionLabel == null -> LabStatusBadge("Unavailable", LabTone.NEUTRAL)
            outlinedAction -> OutlinedButton(onClick = onAction) { Text(actionLabel) }
            else -> Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}
