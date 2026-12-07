package com.example.droidsample.ui.enterprise

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.enterprise.EnterpriseAndBackupLab
import com.example.droidsample.enterprise.ImsDiagnosticsLab
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/** Tabs hosted within [EnterpriseBackupImsScreen]. */
private enum class EnterpriseTab(val title: String, val icon: ImageVector) {
    DEVICE_POLICY_AND_BACKUP("Policy & Backup", Icons.Default.Lock),
    IMS_TELEPHONY("IMS / VoWiFi / RCS", Icons.Default.Call),
}

/**
 * Interactive Material 3 screen showcasing Android Enterprise (`DevicePolicyManager`),
 * `BackupManager`, and IMS Telephony (`ImsManager`, `ImsMmTelManager`, `ImsRcsManager`).
 */
@Composable
fun EnterpriseBackupImsScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val enterpriseLab = remember(context) { EnterpriseAndBackupLab(context) }
    val imsLab = remember(context) { ImsDiagnosticsLab(context) }
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val tabs = EnterpriseTab.entries

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    DroidLabScaffold(
        title = "Enterprise, Backup & IMS",
        subtitle = "DevicePolicyManager • BackupManager • IMS",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
    ) {
        when (tabs[selectedTabIndex]) {
            EnterpriseTab.DEVICE_POLICY_AND_BACKUP -> DeviceAdminAndBackupTab(lab = enterpriseLab, onShowMessage = showMessage)
            EnterpriseTab.IMS_TELEPHONY -> ImsTelephonyTab(lab = imsLab, onShowMessage = showMessage)
        }
    }
}
