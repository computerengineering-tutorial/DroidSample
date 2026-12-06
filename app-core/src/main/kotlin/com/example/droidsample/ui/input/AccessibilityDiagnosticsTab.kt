package com.example.droidsample.ui.input

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.input.AccessibilityDiagnostics
import com.example.droidsample.input.AccessibilityEnvironmentSnapshot
import com.example.droidsample.input.AccessibilityServiceSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Tab displaying accessibility environment diagnostics, recommended timeout calculation, and active services. */
@Composable
internal fun AccessibilityDiagnosticsTab(
    diagnostics: AccessibilityDiagnostics,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var useFlowStream by remember { mutableStateOf(false) }
    val stateFlowSnapshot by diagnostics.snapshot.collectAsStateWithLifecycle()
    val observedSnapshot by remember(diagnostics) { diagnostics.observeEnvironment() }
        .collectAsStateWithLifecycle(initialValue = stateFlowSnapshot)
    val snapshot = if (useFlowStream) observedSnapshot else stateFlowSnapshot

    var originalTimeoutMs by remember { mutableFloatStateOf(3000f) }
    var includeIconsFlag by remember { mutableStateOf(true) }
    var includeTextFlag by remember { mutableStateOf(true) }
    var includeControlsFlag by remember { mutableStateOf(false) }

    val uiContentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        var flags = 0
        if (includeIconsFlag) flags = flags or AccessibilityManager.FLAG_CONTENT_ICONS
        if (includeTextFlag) flags = flags or AccessibilityManager.FLAG_CONTENT_TEXT
        if (includeControlsFlag) flags = flags or AccessibilityManager.FLAG_CONTENT_CONTROLS
        flags
    } else {
        0
    }

    val recommendedTimeoutMs = remember(
        snapshot.capturedAtMs,
        originalTimeoutMs,
        uiContentFlags,
    ) {
        diagnostics.getRecommendedTimeoutMillis(
            originalTimeoutMs = originalTimeoutMs.roundToInt(),
            uiContentFlags = uiContentFlags,
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            EnvironmentSnapshotCard(
                snapshot = snapshot,
                useFlowStream = useFlowStream,
                onUseFlowStreamChange = { useFlowStream = it },
                onRefresh = { diagnostics.captureSnapshot() },
                onOpenSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }

        item {
            RecommendedTimeoutCard(
                originalTimeoutMs = originalTimeoutMs,
                onOriginalTimeoutChange = { originalTimeoutMs = it },
                includeIconsFlag = includeIconsFlag,
                onIncludeIconsChange = { includeIconsFlag = it },
                includeTextFlag = includeTextFlag,
                onIncludeTextChange = { includeTextFlag = it },
                includeControlsFlag = includeControlsFlag,
                onIncludeControlsChange = { includeControlsFlag = it },
                recommendedTimeoutMs = recommendedTimeoutMs,
            )
        }

        item {
            InputSectionHeader(
                title = "Enabled Accessibility Services (${snapshot.enabledServices.size})",
                subtitle = "Active services reported by AccessibilityManager",
            )
        }

        if (snapshot.enabledServices.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No accessibility services are currently enabled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(snapshot.enabledServices, key = { it.id }) { service ->
                AccessibilityServiceCard(service = service)
            }
        }
    }
}

/** Card showing the captured [AccessibilityEnvironmentSnapshot] with stream/refresh controls and settings shortcut. */
@Composable
private fun EnvironmentSnapshotCard(
    snapshot: AccessibilityEnvironmentSnapshot,
    useFlowStream: Boolean,
    onUseFlowStreamChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val formattedTime = remember(snapshot.capturedAtMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(snapshot.capturedAtMs))
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Accessibility Environment",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Captured at $formattedTime",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Capture snapshot")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InputStatusPill(
                    text = if (snapshot.isEnabled) "A11y Enabled" else "A11y Disabled",
                    active = snapshot.isEnabled,
                )
                InputStatusPill(
                    text = if (snapshot.isTouchExplorationEnabled) {
                        "Touch Exploration ON"
                    } else {
                        "Touch Exploration OFF"
                    },
                    active = snapshot.isTouchExplorationEnabled,
                )
            }

            HorizontalDivider()

            InputKeyValueRow("Font Scale", "${"%.2f".format(snapshot.fontScale)}x")
            InputKeyValueRow(
                "Animator Duration Scale",
                "${"%.2f".format(snapshot.animatorDurationScale)}x",
            )
            InputKeyValueRow(
                "Transition Animation Scale",
                "${"%.2f".format(snapshot.transitionAnimationScale)}x",
            )
            InputKeyValueRow(
                "Window Animation Scale",
                "${"%.2f".format(snapshot.windowAnimationScale)}x",
            )
            InputKeyValueRow(
                "High Contrast Text",
                if (snapshot.highContrastTextEnabled) "Enabled" else "Disabled",
            )
            InputKeyValueRow(
                "Audio Description (API 33+)",
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (snapshot.isAudioDescriptionRequested) "Requested" else "Not Requested"
                } else {
                    "Requires API 33+"
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Observe via observeEnvironment() Flow",
                    style = MaterialTheme.typography.bodySmall,
                )
                Switch(checked = useFlowStream, onCheckedChange = onUseFlowStreamChange)
            }

            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Open System Accessibility Settings")
            }
        }
    }
}

/** Interactive card for computing and previewing recommended accessibility timeouts from base duration and content flags. */
@Composable
private fun RecommendedTimeoutCard(
    originalTimeoutMs: Float,
    onOriginalTimeoutChange: (Float) -> Unit,
    includeIconsFlag: Boolean,
    onIncludeIconsChange: (Boolean) -> Unit,
    includeTextFlag: Boolean,
    onIncludeTextChange: (Boolean) -> Unit,
    includeControlsFlag: Boolean,
    onIncludeControlsChange: (Boolean) -> Unit,
    recommendedTimeoutMs: Int,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InputSectionHeader(
                title = "Recommended Timeout Calculator (API 29+)",
                subtitle = "AccessibilityManager.getRecommendedTimeoutMillis()",
            )
            Text(
                text = "Base Timeout: ${originalTimeoutMs.roundToInt()} ms",
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = originalTimeoutMs,
                onValueChange = onOriginalTimeoutChange,
                valueRange = 1000f..15000f,
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                FlagCheckboxRow(
                    label = "FLAG_CONTENT_ICONS",
                    checked = includeIconsFlag,
                    onCheckedChange = onIncludeIconsChange,
                )
                FlagCheckboxRow(
                    label = "FLAG_CONTENT_TEXT",
                    checked = includeTextFlag,
                    onCheckedChange = onIncludeTextChange,
                )
                FlagCheckboxRow(
                    label = "FLAG_CONTENT_CONTROLS",
                    checked = includeControlsFlag,
                    onCheckedChange = onIncludeControlsChange,
                )
            } else {
                Text(
                    text = "Content flags require Android 10 (API 29)+; returning base timeout.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider()
            InputKeyValueRow(
                label = "Recommended Timeout",
                value = "$recommendedTimeoutMs ms",
            )
        }
    }
}

/** Labeled checkbox row used to toggle a single flag option. */
@Composable
private fun FlagCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = label, style = MaterialTheme.typography.bodySmall)
    }
}

/** Card summarizing an enabled [AccessibilityServiceSummary] entry. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccessibilityServiceCard(
    service: AccessibilityServiceSummary,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = service.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (service.packageName.isNotBlank()) {
                Text(
                    text = service.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "ID: ${service.id}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (service.feedbackTypes.isNotEmpty()) {
                Text(
                    text = "Feedback Types",
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    service.feedbackTypes.forEach { type ->
                        InputStatusPill(text = type, active = true)
                    }
                }
            }

            if (service.capabilities.isNotEmpty()) {
                Text(
                    text = "Capabilities",
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    service.capabilities.forEach { capability ->
                        InputStatusPill(text = capability, active = false)
                    }
                }
            }
        }
    }
}
