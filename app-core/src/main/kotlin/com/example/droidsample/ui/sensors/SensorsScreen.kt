package com.example.droidsample.ui.sensors

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.AvTimer
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CompassCalibration
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.sensors.HingeAngleSample
import com.example.droidsample.sensors.NovelSensorManager
import com.example.droidsample.sensors.SamplingDelay
import com.example.droidsample.sensors.SensorInventoryManager
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.flow.collectLatest

/**
 * Top-level navigation tabs available in [SensorsScreen].
 *
 * @property title Display title shown in the tab strip.
 * @property icon Icon paired with the tab label.
 */
enum class SensorTab(val title: String, val icon: ImageVector) {
    /** Full device sensor inventory and direct channel inspector. */
    CATALOG("Catalog", Icons.Default.Category),

    /** Live 3-axis oscilloscope for accelerometer, gyroscope, gravity, and linear accel. */
    MOTION("Motion", Icons.Default.Timeline),

    /** Ambient light, barometric pressure, temperature, and humidity gauges. */
    ENVIRONMENT("Environment", Icons.Default.WbSunny),

    /** 3D compass rose, artificial horizon tilt, magnetic field, and proximity view. */
    COMPASS("3D Compass", Icons.Default.CompassCalibration),

    /** Step counter progress ring, step detector pulse, and significant motion trigger. */
    PEDOMETER("Steps", Icons.AutoMirrored.Filled.DirectionsWalk),

    /** Foldable hinge angle, head tracker, true-north heading, and 6-DoF pose. */
    NOVEL("Novel / XR", Icons.Default.Sensors),

    /** Interactive SensorDirectChannel, MemoryFile, HardwareBuffer, and dynamic sensor lab. */
    DIRECT_CHANNEL("Direct Channel", Icons.Default.Cable),
}

/**
 * Main sensors diagnostics screen hosting the sampling rate selector, foldable hinge angle
 * status, and tabbed views for catalog, motion, environment, compass, step tracking, and novel sensors.
 */
@Composable
fun SensorsScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val inventoryManager = remember(context) { SensorInventoryManager(context) }
    val novelManager = remember(context) { NovelSensorManager(context) }

    val allSensors = remember(inventoryManager) { inventoryManager.getAllSensors() }
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var currentSamplingDelay by remember { mutableStateOf(SamplingDelay.UI) }
    var isRateMenuExpanded by remember { mutableStateOf(false) }

    var hingeSample by remember { mutableStateOf(HingeAngleSample()) }
    val hasHinge = remember(novelManager) { novelManager.hasHingeAngleSensor() }

    LaunchedEffect(hasHinge) {
        if (hasHinge) {
            novelManager.observeHingeAngle().collectLatest {
                hingeSample = it
            }
        }
    }

    val tabs = remember {
        SensorTab.entries.map { LabTab(title = it.title, icon = it.icon) }
    }

    DroidLabScaffold(
        title = "Sensors & Diagnostics",
        subtitle = if (hasHinge) {
            "Foldable: ${hingeSample.posture.displayName} (${hingeSample.angleDegrees.toInt()}°)"
        } else {
            null
        },
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        actions = {
            Box(modifier = Modifier.padding(end = DroidSpacing.sm)) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = { isRateMenuExpanded = true },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = DroidSpacing.sm, vertical = DroidSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AvTimer,
                            contentDescription = "Sampling Rate",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Spacer(modifier = Modifier.width(DroidSpacing.xs))
                        Text(
                            text = currentSamplingDelay.displayName.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }

                DropdownMenu(
                    expanded = isRateMenuExpanded,
                    onDismissRequest = { isRateMenuExpanded = false },
                ) {
                    SamplingDelay.entries.forEach { delayOption ->
                        DropdownMenuItem(
                            text = { Text(delayOption.displayName) },
                            onClick = {
                                currentSamplingDelay = delayOption
                                isRateMenuExpanded = false
                            },
                        )
                    }
                }
            }
        },
    ) {
        when (SensorTab.entries[selectedTabIndex.coerceIn(0, SensorTab.entries.lastIndex)]) {
            SensorTab.CATALOG -> SensorCatalogView(
                sensors = allSensors,
                inventoryManager = inventoryManager,
            )
            SensorTab.MOTION -> MotionOscilloscopeView(samplingDelay = currentSamplingDelay)
            SensorTab.ENVIRONMENT -> EnvironmentalSensorsView(samplingDelay = currentSamplingDelay)
            SensorTab.COMPASS -> Compass3DView(samplingDelay = currentSamplingDelay)
            SensorTab.PEDOMETER -> StepTrackerView(samplingDelay = currentSamplingDelay)
            SensorTab.NOVEL -> NovelSensorsView(samplingDelay = currentSamplingDelay)
            SensorTab.DIRECT_CHANNEL -> DirectChannelTab(inventoryManager = inventoryManager)
        }
    }
}
