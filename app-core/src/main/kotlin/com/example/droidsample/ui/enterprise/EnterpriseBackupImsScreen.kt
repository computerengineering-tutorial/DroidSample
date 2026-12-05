package com.example.droidsample.ui.enterprise

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.enterprise.EnterpriseAndBackupLab
import com.example.droidsample.enterprise.ImsDiagnosticsLab
import kotlinx.coroutines.launch

/**
 * Tabs hosted within [EnterpriseBackupImsScreen].
 */
private enum class EnterpriseTab(val title: String) {
    DEVICE_POLICY_AND_BACKUP("DevicePolicy & Backup"),
    IMS_TELEPHONY("IMS & VoWiFi / RCS")
}

/**
 * Interactive Material 3 screen showcasing Android Enterprise (`DevicePolicyManager`),
 * `BackupManager`, and IMS Telephony (`ImsManager`, `ImsMmTelManager`, `ImsRcsManager`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseBackupImsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val enterpriseLab = remember(context) { EnterpriseAndBackupLab(context) }
    val imsLab = remember(context) { ImsDiagnosticsLab(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Enterprise, Backup & IMS") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                EnterpriseTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) }
                    )
                }
            }

            when (EnterpriseTab.entries[selectedTabIndex]) {
                EnterpriseTab.DEVICE_POLICY_AND_BACKUP -> DeviceAdminAndBackupTab(
                    lab = enterpriseLab,
                    onShowMessage = showMessage
                )
                EnterpriseTab.IMS_TELEPHONY -> ImsTelephonyTab(
                    lab = imsLab,
                    onShowMessage = showMessage
                )
            }
        }
    }
}
