package com.example.droidsample.ui.system

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WorkHistory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.system.NotificationHelper
import com.example.droidsample.system.SystemBroadcastReceiver
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/**
 * Tab destinations for [SystemScreen].
 *
 * @property title Display label shown in the tab strip.
 * @property icon Leading icon for the tab.
 */
enum class SystemScreenTab(val title: String, val icon: ImageVector) {
    /** Interactive notification styles and channel lab. */
    NOTIFICATIONS("Notifications", Icons.Default.Notifications),

    /** Live stream of received system broadcasts. */
    EVENT_LOG("Event Log", Icons.AutoMirrored.Filled.ListAlt),

    /** Real-time battery and power telemetry. */
    BATTERY("Battery & Power", Icons.Default.BatteryChargingFull),

    /** Android 14+ typed foreground service controller. */
    FOREGROUND("Foreground", Icons.Default.PlayCircle),

    /** WorkManager and AlarmManager scheduling lab. */
    SCHEDULER("Scheduler", Icons.Default.Schedule),

    /** JobScheduler and BlobStoreManager lab. */
    JOB_AND_BLOB("JobScheduler & Blob", Icons.Default.WorkHistory),
}

/**
 * Main parent dashboard for System Events, Notifications, Battery Diagnostics,
 * Foreground Services, and Work/Alarm Scheduling.
 */
@Composable
fun SystemScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = SystemScreenTab.entries

    DisposableEffect(Unit) {
        NotificationHelper.initChannels(context)
        SystemBroadcastReceiver.registerDynamic(context)
        onDispose { SystemBroadcastReceiver.unregisterDynamic(context) }
    }

    DroidLabScaffold(
        title = "System Services & Events",
        subtitle = "Notifications, Broadcasts, Telemetry & Background",
        onBack = onBackClick ?: onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (tabs[selectedTabIndex]) {
            SystemScreenTab.NOTIFICATIONS -> NotificationLabView()
            SystemScreenTab.EVENT_LOG -> SystemEventLogView()
            SystemScreenTab.BATTERY -> BatteryHealthView()
            SystemScreenTab.FOREGROUND -> ForegroundServiceView()
            SystemScreenTab.SCHEDULER -> BackgroundSchedulerView()
            SystemScreenTab.JOB_AND_BLOB -> JobSchedulerAndPeopleTab()
        }
    }
}
