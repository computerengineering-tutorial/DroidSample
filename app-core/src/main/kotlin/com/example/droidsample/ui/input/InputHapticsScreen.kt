package com.example.droidsample.ui.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.droidsample.input.AccessibilityDiagnostics
import com.example.droidsample.input.AdvancedHapticsEngine
import com.example.droidsample.input.InputDeviceControllerLab

/** Tab destinations for the Input & Haptics screen. */
private enum class InputHapticsTab(
    val title: String,
    val icon: ImageVector,
) {
    HAPTICS("Advanced Haptics", Icons.Filled.Vibration),
    INPUT_DEVICES("Input & Gamepad/Stylus", Icons.Filled.Gamepad),
    ACCESSIBILITY("Accessibility", Icons.Filled.AccessibilityNew),
}

/**
 * Interactive diagnostics and playground screen for Android haptics,
 * input devices (gamepad/stylus/keyboard), and accessibility environment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InputHapticsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hapticsEngine = remember(context) { AdvancedHapticsEngine(context) }
    val inputLab = remember(context) { InputDeviceControllerLab(context) }
    val accessibilityDiagnostics = remember(context) { AccessibilityDiagnostics(context) }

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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Input, Haptics & A11y",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (tabs[selectedTabIndex] == InputHapticsTab.HAPTICS) {
                        IconButton(onClick = { hapticsEngine.cancel() }) {
                            Icon(
                                imageVector = Icons.Filled.StopCircle,
                                contentDescription = "Stop vibration",
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            when (tabs[selectedTabIndex]) {
                                InputHapticsTab.HAPTICS -> hapticsEngine.refreshCapabilities()
                                InputHapticsTab.INPUT_DEVICES -> inputLab.refreshDevices()
                                InputHapticsTab.ACCESSIBILITY -> accessibilityDiagnostics.captureSnapshot()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp,
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                            )
                        },
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (tabs[selectedTabIndex]) {
                    InputHapticsTab.HAPTICS -> AdvancedHapticsTab(engine = hapticsEngine)
                    InputHapticsTab.INPUT_DEVICES -> InputDevicesTab(lab = inputLab)
                    InputHapticsTab.ACCESSIBILITY -> AccessibilityDiagnosticsTab(
                        diagnostics = accessibilityDiagnostics,
                    )
                }
            }
        }
    }
}

/** Section header displaying a title and optional subtitle. */
@Composable
internal fun InputSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Horizontal row displaying a label alongside its formatted string value. */
@Composable
internal fun InputKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Compact pill badge indicating an active or inactive status. */
@Composable
internal fun InputStatusPill(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    activeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val container = if (active) {
        activeContainerColor
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val content = if (active) {
        activeContentColor
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
