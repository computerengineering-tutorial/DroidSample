package com.example.droidsample.ui.display

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.display.DisplayCapabilitiesEngine
import com.example.droidsample.display.DisplayHashAndWallpaperLab
import com.example.droidsample.display.FoldablePostureTracker
import com.example.droidsample.display.PipAndMultiWindowController
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/**
 * Tabs available in [DisplayFoldablesScreen].
 */
private enum class DisplayTab(val title: String, val icon: ImageVector) {
    FOLDABLE_POSTURE("Foldable & Metrics", Icons.Default.AspectRatio),
    DISPLAY_CAPABILITIES("Display Capabilities", Icons.Default.Monitor),
    PIP_MULTI_WINDOW("PiP & Multi-Window", Icons.Default.PictureInPictureAlt),
    DISPLAY_HASH_WALLPAPER("DisplayHash & Wallpaper", Icons.Default.Fingerprint),
}

/**
 * Interactive showcase screen for Foldable Posture & WindowMetrics,
 * Display Capabilities, and Picture-in-Picture & Multi-Window controls.
 */
@Composable
fun DisplayFoldablesScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    val postureTracker = remember { FoldablePostureTracker() }
    val capabilitiesEngine = remember(context) { DisplayCapabilitiesEngine(context) }
    val pipController = remember(context) { PipAndMultiWindowController(context) }
    val hashWallpaperLab = remember(context) { DisplayHashAndWallpaperLab(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = DisplayTab.entries

    DroidLabScaffold(
        title = "Display & Foldables",
        subtitle = "Foldable posture, display modes, PiP & multi-window",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (tabs[selectedTabIndex]) {
            DisplayTab.FOLDABLE_POSTURE -> FoldablePostureTab(postureTracker, activity)
            DisplayTab.DISPLAY_CAPABILITIES -> DisplayCapabilitiesTab(capabilitiesEngine)
            DisplayTab.PIP_MULTI_WINDOW -> PipMultiWindowTab(pipController, activity)
            DisplayTab.DISPLAY_HASH_WALLPAPER -> DisplayHashWallpaperTab(hashWallpaperLab)
        }
    }
}

/**
 * Unwraps this [Context] chain to find the hosting [Activity], or returns `null`.
 */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
