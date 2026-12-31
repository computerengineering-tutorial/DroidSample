package com.example.droidsample.ui.calling

import android.Manifest
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.calling.TelecomManagerHelper
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/**
 * Top-level calling feature screen hosted in [DroidLabScaffold] with runtime telecom permission
 * prompts and tabs for Dialer, Call Log, Screening, VoIP, and Pro Telecom diagnostics.
 */
@Composable
fun CallingScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) add(Manifest.permission.MANAGE_OWN_CALLS)
        }
    }
    val permissionState = rememberLabPermissionState(requiredPermissions)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val isDefaultDialer = remember(selectedTabIndex) { TelecomManagerHelper.isDefaultDialer(context) }

    val tabs = remember {
        listOf(
            LabTab("Dialer", Icons.Default.Dialpad),
            LabTab("Call Log", Icons.Default.History),
            LabTab("Screening", Icons.Default.Security),
            LabTab("VoIP & Audio", Icons.Default.PhoneInTalk),
            LabTab("Pro Telecom", Icons.Default.Tune),
        )
    }

    DroidLabScaffold(
        title = "Calling & Telecom",
        subtitle = if (isDefaultDialer) "Role: Default Phone App (Custom In-Call Active)" else "Dialer, Call Log, Screening & Self-Managed VoIP",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Telecom Permissions Needed",
                description = "Grant CALL_PHONE, READ_PHONE_STATE, and READ_CALL_LOG for live calling features.",
                optional = true,
            )
        },
    ) {
        when (selectedTabIndex) {
            0 -> PhoneDialerView()
            1 -> CallLogView()
            2 -> CallScreeningConfigView()
            3 -> VoipCallSimulatorView()
            4 -> CallingExtendedTab(onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } })
        }
    }
}
