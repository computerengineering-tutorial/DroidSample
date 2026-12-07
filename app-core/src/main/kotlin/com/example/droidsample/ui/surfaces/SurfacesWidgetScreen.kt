package com.example.droidsample.ui.surfaces

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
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
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/**
 * Navigation tabs for the Surfaces & Widgets lab screen.
 */
private enum class SurfacesTab(val title: String, val icon: ImageVector) {
    GLANCE_WIDGET("Glance Widget", Icons.Default.Widgets),
    QUICK_SETTINGS("Quick Settings", Icons.Default.Tune),
    APP_SHORTCUTS("App Shortcuts", Icons.AutoMirrored.Filled.Launch),
    SHARE_AND_LINKS("ShareSheet & Links", Icons.Default.Share),
    DEVICE_CONTROLS("Device Controls", Icons.Default.DevicesOther),
}

/**
 * Interactive lab screen for Android app surfaces: Glance AppWidget, Quick Settings Tile,
 * App Shortcuts, and ShareSheet & App Links domain verification.
 */
@Composable
fun SurfacesWidgetScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val tabs = SurfacesTab.entries

    val showMessage: (String) -> Unit = remember(snackbarHostState, coroutineScope) {
        { message ->
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    DroidLabScaffold(
        title = "Surfaces & Widgets",
        subtitle = "Glance, Quick Settings tile, shortcuts & ShareSheet",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
    ) {
        when (tabs[selectedTabIndex]) {
            SurfacesTab.GLANCE_WIDGET -> GlanceWidgetTab(onShowMessage = showMessage)
            SurfacesTab.QUICK_SETTINGS -> QuickSettingsTileTab(onShowMessage = showMessage)
            SurfacesTab.APP_SHORTCUTS -> AppShortcutsTab(onShowMessage = showMessage)
            SurfacesTab.SHARE_AND_LINKS -> ShareSheetAndLinksTab(onShowMessage = showMessage)
            SurfacesTab.DEVICE_CONTROLS -> DeviceControlsTab(onShowMessage = showMessage)
        }
    }
}
