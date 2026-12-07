package com.example.droidsample.ui.input

import android.gesture.Gesture
import android.gesture.GestureOverlayView
import android.graphics.Color
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.input.GestureImeLab
import com.example.droidsample.input.ImeEntrySummary
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for [android.gesture.GestureOverlayView] stroke capture & recognition
 * and [InputMethodManager] / stylus handwriting diagnostics.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GestureImeTab(
    lab: GestureImeLab,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val gestureSummary by lab.gestureSummary.collectAsStateWithLifecycle()
    val imeReport by lab.imeReport.collectAsStateWithLifecycle()

    var gestureNameInput by remember { mutableStateOf("circle") }
    var multiStrokeMode by remember { mutableStateOf(true) }
    var verticalOrientation by remember { mutableStateOf(true) }
    var lastCapturedGesture by remember { mutableStateOf<Gesture?>(null) }
    var overlayRef by remember { mutableStateOf<GestureOverlayView?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var subtypeInspection by remember { mutableStateOf(lab.inspectActiveImeSubtypes()) }
    var boundsSample by remember { mutableStateOf(lab.buildEditorBoundsAndDeleteRangeSample()) }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Gestures & Stylus IME",
                icon = Icons.Filled.Gesture,
                headerAction = {
                    IconButton(onClick = { lab.refreshAll() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Gesture & IME")
                    }
                },
                metrics = listOf(
                    LabMetric("Templates", gestureSummary.totalEntries.toString(), Icons.Filled.Gesture, LabTone.PRIMARY),
                    LabMetric("Enabled IMEs", imeReport.enabledImes.size.toString(), Icons.Filled.Keyboard, LabTone.INFO),
                    LabMetric("Stylus HW", if (imeReport.isStylusHandwritingAvailable) "Ready" else "No", Icons.Filled.Draw, if (imeReport.isStylusHandwritingAvailable) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("IME Active", if (imeReport.isActive) "Yes" else "No", Icons.Filled.Keyboard, if (imeReport.isActive) LabTone.SUCCESS else LabTone.NEUTRAL),
                ),
            )
        }

        statusBanner?.let { msg ->
            item {
                LabBanner(message = msg, title = "Gesture / IME Status", tone = LabTone.INFO)
            }
        }

        item {
            LabSectionCard(
                title = "GestureOverlayView & GestureLibrary",
                subtitle = "Draw a stroke below to recognize or save into private store",
                icon = Icons.Filled.Gesture,
                headerAction = {
                    IconButton(onClick = {
                        overlayRef?.clear(false)
                        lastCapturedGesture = null
                    }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear gesture")
                    }
                },
            ) {
                LabSwitchRow("Multi-Stroke Gesture Mode", multiStrokeMode, { multiStrokeMode = it })
                LabSwitchRow("Vertical Overlay Orientation", verticalOrientation, { verticalOrientation = it })

                Surface(
                    modifier = Modifier.fillMaxWidth().height(170.dp),
                    shape = RoundedCornerShape(DroidSpacing.tileCorner),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.4f),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                GestureOverlayView(ctx).apply {
                                    gestureColor = Color.CYAN
                                    uncertainGestureColor = Color.GRAY
                                    gestureStrokeWidth = 8f
                                    addOnGesturePerformedListener { _, gesture ->
                                        lastCapturedGesture = gesture
                                        lab.recognizeGesture(gesture)
                                    }
                                    overlayRef = this
                                }
                            },
                            update = { view ->
                                view.gestureStrokeType = if (multiStrokeMode) {
                                    GestureOverlayView.GESTURE_STROKE_TYPE_MULTIPLE
                                } else {
                                    GestureOverlayView.GESTURE_STROKE_TYPE_SINGLE
                                }
                                view.orientation = if (verticalOrientation) {
                                    GestureOverlayView.ORIENTATION_VERTICAL
                                } else {
                                    GestureOverlayView.ORIENTATION_HORIZONTAL
                                }
                            },
                        )
                        Text(
                            text = "Draw gesture here",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }

                LabTextField(
                    value = gestureNameInput,
                    onValueChange = { gestureNameInput = it },
                    label = "Template Name",
                    placeholder = "e.g. circle, check, zigzag",
                )
                LabActionRow(
                    listOf(
                        LabAction("Save Gesture", {
                            val g = lastCapturedGesture ?: overlayRef?.gesture
                            if (g != null) {
                                val saved = lab.saveGesture(gestureNameInput, g)
                                statusBanner = if (saved) "Saved template '$gestureNameInput'" else "Failed to save template"
                            } else {
                                statusBanner = "Draw a gesture first before saving"
                            }
                        }, Icons.Filled.Save),
                        LabAction("Recognize", {
                            val g = lastCapturedGesture ?: overlayRef?.gesture
                            if (g != null) {
                                val preds = lab.recognizeGesture(g)
                                statusBanner = "Recognized ${preds.size} candidate(s)"
                            } else {
                                statusBanner = "Draw a gesture first"
                            }
                        }, Icons.Filled.Gesture, LabActionStyle.TONAL),
                        LabAction("Remove '${gestureNameInput.trim()}'", {
                            val removed = lab.removeGestureEntry(gestureNameInput.trim())
                            statusBanner = if (removed) "Removed '${gestureNameInput.trim()}'" else "Nothing removed"
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )

                HorizontalDivider()
                LabKeyValueList(
                    "Stored Entries (${gestureSummary.totalEntries})" to gestureSummary.entryNames.joinToString().ifBlank { "None" },
                    "Last Strokes / Length" to "${gestureSummary.lastStrokeCount} strokes • ${"%.1f".format(gestureSummary.lastLengthPx)} px",
                    "Last Bounding Box" to gestureSummary.lastBoundsSummary,
                    monospace = true,
                )
                if (gestureSummary.lastRecognized.isNotEmpty()) {
                    Text("Top Predictions", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        gestureSummary.lastRecognized.forEach { pred ->
                            LabStatusBadge("${pred.name}: ${"%.2f".format(pred.score)}", tone = LabTone.SUCCESS)
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "InputMethodManager & Stylus Handwriting",
                subtitle = "API 33-35+ Handwriting & CursorAnchorInfo",
                icon = Icons.Filled.Draw,
            ) {
                LabBooleanList(
                    "Accepting Text" to imeReport.isAcceptingText,
                    "IME Active" to imeReport.isActive,
                    "Stylus Handwriting (API 34+)" to imeReport.isStylusHandwritingAvailable,
                    "Connectionless Stylus (API 35+)" to imeReport.isConnectionlessStylusHandwritingAvailable,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueRow("CursorAnchorInfo", imeReport.cursorAnchorSummary, monospace = true)
                LabKeyValueRow("HandwritingGesture (API 34+)", imeReport.handwritingGestureNotes, monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Start Stylus HW", {
                            statusBanner = lab.startStylusHandwriting(hostView)
                        }, Icons.Filled.Draw, LabActionStyle.TONAL),
                        LabAction("Prepare Delegation", {
                            statusBanner = lab.triggerHandwritingDelegation(hostView, accept = false)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Accept Delegation", {
                            statusBanner = lab.triggerHandwritingDelegation(hostView, accept = true)
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "IME Subtypes & InputMethodService Metadata",
                subtitle = "getCurrentInputMethodInfo / Subtype / EnabledSubtypes",
                icon = Icons.Filled.Keyboard,
                headerAction = {
                    IconButton(onClick = { subtypeInspection = lab.inspectActiveImeSubtypes() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh IME Subtypes")
                    }
                },
            ) {
                LabKeyValueList(
                    "Current IME ID (API 34+)" to subtypeInspection.currentImeId,
                    "Current Subtype Locale" to subtypeInspection.currentSubtypeLocale,
                    "Current Subtype Mode" to subtypeInspection.currentSubtypeMode,
                    "Last Subtype Locale" to subtypeInspection.lastSubtypeLocale,
                    "Enabled Subtypes (${subtypeInspection.enabledSubtypes.size})" to subtypeInspection.enabledSubtypes.joinToString("; ").ifBlank { "None" },
                    monospace = true,
                )
                LabCodeBlock(
                    text = subtypeInspection.inputMethodServiceSummary,
                    title = "InputMethodService & ExtractEditText Summary",
                )
            }
        }

        item {
            LabSectionCard(
                title = "EditorBoundsInfo & DeleteRangeGesture",
                subtitle = "API 33+ EditorBoundsInfo.Builder & API 34+ DeleteRangeGesture",
                icon = Icons.Filled.Draw,
            ) {
                LabBooleanRow("EditorBoundsInfo Supported (API 33+)", boundsSample.supported, trueLabel = "Yes", falseLabel = "No")
                LabKeyValueList(
                    "Editor Bounds" to boundsSample.editorBounds,
                    "Handwriting Bounds" to boundsSample.handwritingBounds,
                    "DeleteRangeGesture" to boundsSample.deleteRangeSummary,
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Build Sample", {
                            boundsSample = lab.buildEditorBoundsAndDeleteRangeSample()
                            statusBanner = "Built EditorBoundsInfo & DeleteRangeGesture sample"
                        }, Icons.Filled.Draw, LabActionStyle.TONAL),
                    ),
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "Enabled & Installed IMEs (${imeReport.enabledImes.size} / ${imeReport.installedImes.size})",
                subtitle = "InputMethodInfo stylus & subtype inspection",
                icon = Icons.Filled.Keyboard,
            ) {
                if (imeReport.enabledImes.isNotEmpty()) {
                    Text("Enabled IMEs", style = MaterialTheme.typography.labelMedium)
                    imeReport.enabledImes.forEach { ime ->
                        ImeEntryBlock(
                            ime = ime,
                            onOpenLanguageSettings = {
                                val intent = lab.createImeSettingsIntent(ime.id, stylusSettings = false)
                                if (intent != null) {
                                    runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                } else {
                                    statusBanner = "Language settings intent requires API 33+"
                                }
                            },
                            onOpenStylusSettings = {
                                val intent = lab.createImeSettingsIntent(ime.id, stylusSettings = true)
                                if (intent != null) {
                                    runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                } else {
                                    statusBanner = "Stylus handwriting settings intent requires API 34+"
                                }
                            },
                        )
                    }
                }
                if (imeReport.installedImes.isNotEmpty()) {
                    HorizontalDivider()
                    Text("All Installed IMEs (${imeReport.installedImes.size})", style = MaterialTheme.typography.labelMedium)
                    imeReport.installedImes.forEach { ime ->
                        LabKeyValueRow(
                            label = ime.packageName,
                            value = "enabled=${ime.isEnabled} subtypes=${ime.subtypeCount} stylus=${ime.supportsStylusHandwriting}",
                            monospace = true,
                        )
                    }
                }
            }
        }
    }
}

/** Renders all [ImeEntrySummary] fields and settings launch actions. */
@Composable
private fun ImeEntryBlock(
    ime: ImeEntrySummary,
    onOpenLanguageSettings: () -> Unit,
    onOpenStylusSettings: () -> Unit,
) {
    LabKeyValueList(
        "ID" to ime.id,
        "Package / Service" to "${ime.packageName} / ${ime.serviceName}",
        "Settings Activity" to (ime.settingsActivity ?: "None"),
        "Subtypes / Enabled" to "${ime.subtypeCount} / ${ime.isEnabled}",
        "Stylus / Connectionless" to "${ime.supportsStylusHandwriting} / ${ime.supportsConnectionlessStylusHandwriting}",
        monospace = true,
    )
    LabActionRow(
        listOf(
            LabAction("Language Settings", onOpenLanguageSettings, style = LabActionStyle.OUTLINED),
            LabAction("Stylus Settings", onOpenStylusSettings, style = LabActionStyle.OUTLINED),
        ),
    )
}
