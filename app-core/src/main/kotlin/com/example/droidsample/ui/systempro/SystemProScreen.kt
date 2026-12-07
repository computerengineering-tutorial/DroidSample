package com.example.droidsample.ui.systempro

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.systempro.ExactAlarmScheduler
import com.example.droidsample.systempro.PowerAndThermalLab
import com.example.droidsample.systempro.ProcessAndExitDiagnostics
import com.example.droidsample.systempro.RichNotificationEngine
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/**
 * Tab destinations for [SystemProScreen].
 *
 * @property title Display label shown in the tab strip.
 */
private enum class SystemProTab(val title: String) {
    PROCESS_EXITS("Process & ExitReasons"),
    POWER_THERMAL("Power & Thermal Lab"),
    RICH_NOTIFICATIONS("Rich Notifications"),
    EXACT_ALARMS("Exact Alarms"),
    SECURITY_PROFILING("Security & Profiling"),
    STRICT_MODE_HEALTH("StrictMode & Health"),
    LISTENER_SANDBOX("Listener & Sandbox"),
    PRIVACY_SANDBOX("Privacy Sandbox"),
}

/**
 * Entry point UI for System Pro diagnostics and platform labs:
 * Process & ExitReasons, Power & Thermal Lab, Rich Notifications, Exact Alarms, and Security & Profiling.
 */
@Composable
fun SystemProScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val diagnostics = remember(appContext) { ProcessAndExitDiagnostics(appContext) }
    val powerLab = remember(appContext) { PowerAndThermalLab(appContext) }
    val notificationEngine = remember(appContext) { RichNotificationEngine(appContext) }
    val alarmScheduler = remember(appContext) { ExactAlarmScheduler(appContext) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    DisposableEffect(powerLab) {
        onDispose { powerLab.releaseWakeLock() }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = SystemProTab.entries

    DroidLabScaffold(
        title = "System Pro Lab",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
    ) {
        when (tabs[selectedTabIndex]) {
            SystemProTab.PROCESS_EXITS -> ProcessAndExitsTab(diagnostics = diagnostics)
            SystemProTab.POWER_THERMAL -> PowerAndThermalTab(powerLab = powerLab, diagnostics = diagnostics)
            SystemProTab.RICH_NOTIFICATIONS -> RichNotificationsTab(engine = notificationEngine)
            SystemProTab.EXACT_ALARMS -> ExactAlarmsTab(scheduler = alarmScheduler)
            SystemProTab.SECURITY_PROFILING -> SystemProExtendedTab(
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
            SystemProTab.STRICT_MODE_HEALTH -> StrictModeAndHealthTab(
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
            SystemProTab.LISTENER_SANDBOX -> ListenerAndSandboxTab(
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
            SystemProTab.PRIVACY_SANDBOX -> PrivacySandboxTab(
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
        }
    }
}
