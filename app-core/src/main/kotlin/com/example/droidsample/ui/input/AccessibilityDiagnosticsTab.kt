package com.example.droidsample.ui.input

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.input.AccessibilityDiagnostics
import com.example.droidsample.input.AccessibilityServiceSummary
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/** Tab displaying accessibility environment diagnostics, recommended timeout calculation, and active services. */
@Composable
internal fun AccessibilityDiagnosticsTab(
    diagnostics: AccessibilityDiagnostics,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    var useFlowStream by remember { mutableStateOf(false) }
    var actionStatus by remember { mutableStateOf<String?>(null) }
    var nodeInspection by remember { mutableStateOf(diagnostics.inspectRootViewAccessibilityNode(hostView)) }
    var gestureSample by remember { mutableStateOf(diagnostics.buildSampleGestureDescription()) }
    val stateFlowSnapshot by diagnostics.snapshot.collectAsStateWithLifecycle()
    val observedSnapshot by remember(diagnostics) { diagnostics.observeEnvironment() }.collectAsStateWithLifecycle(initialValue = stateFlowSnapshot)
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
    } else 0

    val recommendedTimeoutMs = remember(snapshot.capturedAtMs, originalTimeoutMs, uiContentFlags) {
        diagnostics.getRecommendedTimeoutMillis(originalTimeoutMs = originalTimeoutMs.roundToInt(), uiContentFlags = uiContentFlags)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Accessibility Overview",
                icon = Icons.Filled.AccessibilityNew,
                metrics = listOf(
                    LabMetric("Accessibility", if (snapshot.isEnabled) "Enabled" else "Off", Icons.Filled.AccessibilityNew, if (snapshot.isEnabled) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Touch Explore", if (snapshot.isTouchExplorationEnabled) "ON" else "OFF", Icons.Filled.TouchApp, if (snapshot.isTouchExplorationEnabled) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Services", snapshot.enabledServices.size.toString(), Icons.Filled.SettingsAccessibility, if (snapshot.enabledServices.isNotEmpty()) LabTone.PRIMARY else LabTone.NEUTRAL),
                    LabMetric("Font Scale", "${"%.2f".format(snapshot.fontScale)}x", Icons.Filled.FormatSize, LabTone.NEUTRAL),
                ),
            )
        }

        item {
            val audioDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (snapshot.isAudioDescriptionRequested) "Requested" else "Not Requested"
            } else "Requires API 33+"

            LabSectionCard(
                title = "Accessibility Environment",
                subtitle = "Captured at ${LabFormatters.formatTimestamp(snapshot.capturedAtMs)}",
                headerAction = {
                    IconButton(onClick = { diagnostics.captureSnapshot() }) { Icon(Icons.Filled.Refresh, contentDescription = "Capture snapshot") }
                },
            ) {
                LabKeyValueList(
                    "Font Scale" to "${"%.2f".format(snapshot.fontScale)}x",
                    "Animator Duration Scale" to "${"%.2f".format(snapshot.animatorDurationScale)}x",
                    "Transition Animation Scale" to "${"%.2f".format(snapshot.transitionAnimationScale)}x",
                    "Window Animation Scale" to "${"%.2f".format(snapshot.windowAnimationScale)}x",
                    "High Contrast Text" to if (snapshot.highContrastTextEnabled) "Enabled" else "Disabled",
                    "Platform High Contrast (API 36+)" to if (snapshot.isHighContrastPlatformEnabled) "Enabled" else "Disabled",
                    "Audio Description (API 33+)" to audioDesc,
                    "A11y Button Supported (API 27+)" to if (snapshot.isAccessibilityButtonSupported) "Yes" else "No",
                    "From A11y Tool (API 34+)" to if (snapshot.isRequestFromAccessibilityTool) "Yes" else "No",
                    "Focus Color (API 33+)" to "0x${snapshot.focusColor.toString(16)}",
                    "Focus Stroke Width (API 33+)" to "${snapshot.focusStrokeWidth} px",
                    "Installed Services" to "${snapshot.installedServices.size}",
                    monospace = true,
                )
                LabSwitchRow("Observe via observeEnvironment() Flow", useFlowStream, { useFlowStream = it })
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Open System Accessibility Settings",
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                                Unit
                            },
                        ),
                        LabAction(
                            label = "Announce",
                            style = LabActionStyle.TONAL,
                            onClick = {
                                val ok = diagnostics.sendDiagnosticAnnouncement("DroidSample accessibility test")
                                actionStatus = if (ok) "Sent diagnostic AccessibilityEvent" else "Accessibility disabled"
                            },
                        ),
                        LabAction(
                            label = "Interrupt",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                val ok = diagnostics.interruptFeedback()
                                actionStatus = if (ok) "Interrupted accessibility feedback" else "Accessibility disabled"
                            },
                        ),
                        LabAction(
                            label = "Toggle Preparer",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                val active = diagnostics.toggleRequestPreparer(hostView)
                                actionStatus = "AccessibilityRequestPreparer active=$active"
                            },
                        ),
                    ),
                )
                actionStatus?.let { status ->
                    LabBanner(message = status, tone = LabTone.INFO)
                }
            }
        }

        item {
            LabSectionCard(
                title = "Recommended Timeout Calculator (API 29+)",
                subtitle = "AccessibilityManager.getRecommendedTimeoutMillis()",
                icon = Icons.Filled.Timer,
            ) {
                LabLabeledSlider("Base Timeout", originalTimeoutMs, { originalTimeoutMs = it }, "${originalTimeoutMs.roundToInt()} ms", valueRange = 1000f..15000f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    LabSwitchList(
                        Triple("FLAG_CONTENT_ICONS", includeIconsFlag) { includeIconsFlag = it },
                        Triple("FLAG_CONTENT_TEXT", includeTextFlag) { includeTextFlag = it },
                        Triple("FLAG_CONTENT_CONTROLS", includeControlsFlag) { includeControlsFlag = it },
                    )
                } else {
                    Text("Content flags require Android 10 (API 29)+; returning base timeout.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
                LabKeyValueRow("Recommended Timeout", "$recommendedTimeoutMs ms", monospace = true, tone = LabTone.PRIMARY)
            }
        }

        item {
            LabSectionCard(
                title = "AccessibilityNodeInfo Tree & ExtraData",
                subtitle = "Root node actions, focus, viewId lookup & extra data",
                icon = Icons.Filled.AccessibilityNew,
                headerAction = {
                    IconButton(onClick = { nodeInspection = diagnostics.inspectRootViewAccessibilityNode(hostView) }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Inspect host view node")
                    }
                },
            ) {
                LabKeyValueList(
                    "Root Class" to nodeInspection.rootClassName,
                    "Direct Children" to nodeInspection.childCount.toString(),
                    "Action Count" to nodeInspection.actionCount.toString(),
                    "Sample Actions" to nodeInspection.sampleActions.joinToString().ifBlank { "None" },
                    "Available ExtraData" to nodeInspection.availableExtraData.joinToString().ifBlank { "None" },
                    "ViewId Matches" to nodeInspection.viewIdMatchCount.toString(),
                    monospace = true,
                )
                LabBooleanList(
                    "Data Sensitive (API 34+)" to nodeInspection.isDataSensitive,
                    "Has Input Focus Node" to nodeInspection.hasInputFocusNode,
                    "Has A11y Focus Node" to nodeInspection.hasAccessibilityFocusNode,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabCodeBlock(
                    text = nodeInspection.treeSummary.ifBlank { "Empty tree" },
                    title = "Node Subtree Snapshot",
                )
            }
        }

        item {
            LabSectionCard(
                title = "GestureDescription & StrokeDescription",
                subtitle = "API 24+/26+ AccessibilityService Gesture Builder",
                icon = Icons.Filled.TouchApp,
            ) {
                LabKeyValueList(
                    "Stroke Count / Max" to "${gestureSample.strokeCount} / ${gestureSample.maxStrokeCount}",
                    "Stroke Duration" to "${gestureSample.strokeDurationMs} ms",
                    "Max Gesture Duration" to "${gestureSample.maxGestureDurationMs} ms",
                    "Display ID (API 30+)" to gestureSample.displayId.toString(),
                    "Summary" to gestureSample.summary,
                    monospace = true,
                )
                LabBooleanRow("Stroke Will Continue", gestureSample.willContinue, trueLabel = "Yes", falseLabel = "No")
                LabActionRow(
                    listOf(
                        LabAction("Rebuild GestureDescription", {
                            gestureSample = diagnostics.buildSampleGestureDescription()
                            actionStatus = "Built GestureDescription sample (${gestureSample.strokeCount} stroke)"
                        }, Icons.Filled.TouchApp, LabActionStyle.TONAL),
                    ),
                )
            }
        }

        if (snapshot.enabledServices.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Filled.AccessibilityNew,
                    title = "No Enabled Services (${snapshot.enabledServices.size})",
                    subtitle = "No accessibility services are currently enabled on this device.",
                )
            }
        } else {
            items(snapshot.enabledServices, key = { "enabled_${it.id}" }) { service ->
                AccessibilityServiceCard(service = service)
            }
        }

        if (snapshot.installedServices.isNotEmpty()) {
            item {
                LabCollapsibleSection(
                    title = "Installed Accessibility Services (${snapshot.installedServices.size})",
                    subtitle = "AccessibilityManager.getInstalledAccessibilityServiceList()",
                    icon = Icons.Filled.SettingsAccessibility,
                ) {
                    snapshot.installedServices.forEachIndexed { index, service ->
                        if (index > 0) HorizontalDivider()
                        LabKeyValueList(
                            "Service" to "${service.label} (${service.packageName})",
                            "ID" to service.id,
                            "Settings / Tile" to "${service.settingsActivityName.ifBlank { "None" }} / ${service.tileServiceName.ifBlank { "None" }}",
                            "Timeouts (I/NI)" to "${service.interactiveUiTimeoutMs}ms / ${service.nonInteractiveUiTimeoutMs}ms",
                            monospace = true,
                        )
                    }
                }
            }
        }
    }
}

/** Card summarizing an enabled [AccessibilityServiceSummary] entry. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccessibilityServiceCard(service: AccessibilityServiceSummary) {
    LabSectionCard(title = service.label, subtitle = service.packageName.ifBlank { null }, icon = Icons.Filled.SettingsAccessibility) {
        LabKeyValueList(
            "ID" to service.id,
            "Summary" to service.summary.ifBlank { "N/A" },
            "Intro (API 33+)" to service.intro.ifBlank { "N/A" },
            "Description" to service.description.ifBlank { "N/A" },
            "Timeouts (I / NI)" to "${service.interactiveUiTimeoutMs} ms / ${service.nonInteractiveUiTimeoutMs} ms",
            "Motion Sources (API 34+)" to "0x${service.motionEventSources.toString(16)}",
            "Settings Activity" to service.settingsActivityName.ifBlank { "None" },
            "Tile Service (API 31+)" to service.tileServiceName.ifBlank { "None" },
            monospace = true,
        )
        LabBooleanList(
            "Is Accessibility Tool (API 31+)" to service.isAccessibilityTool,
            "Can Retrieve Window Content" to service.canRetrieveWindowContent,
            trueLabel = "Yes",
            falseLabel = "No",
        )
        if (service.feedbackTypes.isNotEmpty()) {
            Text("Feedback Types", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                service.feedbackTypes.forEach { LabStatusBadge(it, tone = LabTone.PRIMARY) }
            }
        }
        if (service.capabilities.isNotEmpty()) {
            Text("Capabilities", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                service.capabilities.forEach { LabStatusBadge(it, tone = LabTone.NEUTRAL) }
            }
        }
        if (service.flagsDecoded.isNotEmpty()) {
            Text("Flags", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                service.flagsDecoded.forEach { LabStatusBadge(it, tone = LabTone.INFO) }
            }
        }
    }
}
