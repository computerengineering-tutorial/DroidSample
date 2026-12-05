package com.example.droidsample.ui.systempro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.systempro.ExactAlarmScheduler
import com.example.droidsample.systempro.PowerAndThermalLab
import com.example.droidsample.systempro.ProcessAndExitDiagnostics
import com.example.droidsample.systempro.RichNotificationEngine

/** Tab destinations for the System Pro diagnostics screen. */
private enum class SystemProTab(val title: String) {
    PROCESS_EXITS("Process & ExitReasons"),
    POWER_THERMAL("Power & Thermal Lab"),
    RICH_NOTIFICATIONS("Rich Notifications"),
    EXACT_ALARMS("Exact Alarms"),
    SECURITY_PROFILING("Security & Profiling")
}

/**
 * Entry point UI for System Pro diagnostics and platform labs:
 * Process & ExitReasons, Power & Thermal Lab, Rich Notifications, and Exact Alarms.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemProScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appContext = LocalContext.current.applicationContext
    val diagnostics = remember(appContext) { ProcessAndExitDiagnostics(appContext) }
    val powerLab = remember(appContext) { PowerAndThermalLab(appContext) }
    val notificationEngine = remember(appContext) { RichNotificationEngine(appContext) }
    val alarmScheduler = remember(appContext) { ExactAlarmScheduler(appContext) }

    DisposableEffect(powerLab) {
        onDispose {
            powerLab.releaseWakeLock()
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = SystemProTab.entries

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("System Pro Lab") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) }
                    )
                }
            }

            when (tabs[selectedTabIndex]) {
                SystemProTab.PROCESS_EXITS -> ProcessAndExitsTab(
                    diagnostics = diagnostics,
                    modifier = Modifier.weight(1f)
                )

                SystemProTab.POWER_THERMAL -> PowerAndThermalTab(
                    powerLab = powerLab,
                    diagnostics = diagnostics,
                    modifier = Modifier.weight(1f)
                )

                SystemProTab.RICH_NOTIFICATIONS -> RichNotificationsTab(
                    engine = notificationEngine,
                    modifier = Modifier.weight(1f)
                )

                SystemProTab.EXACT_ALARMS -> ExactAlarmsTab(
                    scheduler = alarmScheduler,
                    modifier = Modifier.weight(1f)
                )

                SystemProTab.SECURITY_PROFILING -> SystemProExtendedTab(
                    onShowMessage = {},
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
