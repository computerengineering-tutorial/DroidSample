package com.example.droidsample.ui.input

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.input.AccessibilityDiagnostics
import com.example.droidsample.input.AdvancedHapticsEngine
import com.example.droidsample.input.GestureImeLab
import com.example.droidsample.input.InputDeviceControllerLab
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/** Tab destinations for [InputHapticsScreen]. */
private enum class InputHapticsTab(val title: String, val icon: ImageVector) {
    /** Vibrator capability inspection and haptic effect playback tab. */
    HAPTICS("Haptics", Icons.Filled.Vibration),

    /** Connected input devices and live motion/key capture tab. */
    INPUT_DEVICES("Devices & Pad", Icons.Filled.Gamepad),

    /** Accessibility environment and timeout calculator tab. */
    ACCESSIBILITY("Accessibility", Icons.Filled.AccessibilityNew),

    /** Gesture recognition and stylus IME diagnostics tab. */
    GESTURES_IME("Gestures & IME", Icons.Filled.Gesture),
}

/**
 * Interactive diagnostics and playground screen for Android haptics,
 * input devices (gamepad/stylus/keyboard), and accessibility environment.
 */
@Composable
fun InputHapticsScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hapticsEngine = remember(context) { AdvancedHapticsEngine(context) }
    val inputLab = remember(context) { InputDeviceControllerLab(context) }
    val accessibilityDiagnostics = remember(context) { AccessibilityDiagnostics(context) }
    val gestureImeLab = remember(context) { GestureImeLab(context) }

    DisposableEffect(hapticsEngine, inputLab, accessibilityDiagnostics) {
        inputLab.startListening()
        accessibilityDiagnostics.startListening()
        onDispose {
            inputLab.stopListening()
            accessibilityDiagnostics.stopListening()
            hapticsEngine.cancel()
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = InputHapticsTab.entries

    DroidLabScaffold(
        title = "Input, Haptics & A11y",
        subtitle = "Vibrator effects, controllers & accessibility",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        actions = {
            if (tabs[selectedTabIndex] == InputHapticsTab.HAPTICS) {
                IconButton(onClick = { hapticsEngine.cancel() }) {
                    Icon(Icons.Filled.StopCircle, contentDescription = "Stop vibration")
                }
            }
            IconButton(
                onClick = {
                    when (tabs[selectedTabIndex]) {
                        InputHapticsTab.HAPTICS -> hapticsEngine.refreshCapabilities()
                        InputHapticsTab.INPUT_DEVICES -> inputLab.refreshDevices()
                        InputHapticsTab.ACCESSIBILITY -> accessibilityDiagnostics.captureSnapshot()
                        InputHapticsTab.GESTURES_IME -> gestureImeLab.refreshAll()
                    }
                },
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
            }
        },
    ) {
        when (tabs[selectedTabIndex]) {
            InputHapticsTab.HAPTICS -> AdvancedHapticsTab(engine = hapticsEngine)
            InputHapticsTab.INPUT_DEVICES -> InputDevicesTab(lab = inputLab)
            InputHapticsTab.ACCESSIBILITY -> AccessibilityDiagnosticsTab(diagnostics = accessibilityDiagnostics)
            InputHapticsTab.GESTURES_IME -> GestureImeTab(lab = gestureImeLab)
        }
    }
}
