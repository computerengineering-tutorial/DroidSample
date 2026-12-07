package com.example.droidsample.ui.speech

import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.speech.AssistContentSnapshot
import com.example.droidsample.speech.AssistStructureSummary
import com.example.droidsample.speech.TextClassificationSessionSnapshot
import com.example.droidsample.speech.TextClassificationSummary
import com.example.droidsample.speech.TextClassifierAndAssistLab
import com.example.droidsample.speech.VoiceInteractionProbe
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab showcasing [android.view.textclassifier.TextClassificationManager],
 * [android.app.assist.AssistContent], [android.app.assist.AssistStructure],
 * and [android.service.voice.VoiceInteractionService].
 */
@Composable
fun TextClassifierAndAssistTab(
    lab: TextClassifierAndAssistLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by lab.state.collectAsState()
    var sampleText by rememberSaveable {
        mutableStateOf("Meet Alex at 1600 Amphitheatre Pkwy or email alex@example.com at 3:30 PM.")
    }
    var assistUrl by rememberSaveable {
        mutableStateOf("https://developer.android.com/reference/android/app/assist/AssistContent")
    }
    var assistJsonLd by rememberSaveable {
        mutableStateOf("""{"@context":"https://schema.org","@type":"Article","name":"DroidSample"}""")
    }

    LabTabPage(modifier = modifier) {
        item(key = "text_classifier") {
            TextClassifierCard(
                statusMessage = state.statusMessage,
                sampleText = sampleText,
                onSampleTextChange = { sampleText = it },
                summary = state.classificationSummary,
                sessionSnapshot = state.sessionSnapshot,
                onAnalyze = {
                    lab.analyzeText(sampleText)
                    onShowMessage("Running TextClassifier...")
                },
                onStartSession = {
                    lab.startClassificationSession()
                    onShowMessage("Started TextClassificationSession")
                },
                onRecordSelectionEvent = {
                    lab.recordSelectionEvent()
                    onShowMessage("Recorded SelectionEvent")
                },
                onDestroySession = {
                    lab.destroyClassificationSession()
                    onShowMessage("Destroyed TextClassificationSession")
                },
            )
        }

        item(key = "assist_content") {
            AssistContentCard(
                assistUrl = assistUrl,
                onAssistUrlChange = { assistUrl = it },
                assistJsonLd = assistJsonLd,
                onAssistJsonLdChange = { assistJsonLd = it },
                contentSnapshot = state.assistContentSnapshot,
                structureSummary = state.assistStructureSummary,
                onInspect = {
                    lab.buildAndInspectAssistContent(assistUrl, assistJsonLd)
                    onShowMessage("AssistContent & AssistStructure inspected")
                },
            )
        }

        item(key = "voice_interaction") {
            VoiceInteractionCard(
                probe = state.voiceInteractionProbe,
                onProbe = {
                    lab.probeVoiceInteraction()
                    onShowMessage("VoiceInteractionService probed")
                },
            )
        }
    }
}

/** Interactive card for [android.view.textclassifier.TextClassifier] analysis. */
@Composable
private fun TextClassifierCard(
    statusMessage: String,
    sampleText: String,
    onSampleTextChange: (String) -> Unit,
    summary: TextClassificationSummary?,
    sessionSnapshot: TextClassificationSessionSnapshot?,
    onAnalyze: () -> Unit,
    onStartSession: () -> Unit,
    onRecordSelectionEvent: () -> Unit,
    onDestroySession: () -> Unit,
) {
    LabSectionCard(
        title = "TextClassificationManager",
        subtitle = "Entities, Links, Language & Conversation Actions",
        icon = Icons.Default.Psychology,
        badge = {
            LabStatusBadge(
                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "API 26+" else "API <26",
                tone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) LabTone.INFO else LabTone.WARNING,
            )
        },
    ) {
        LabKeyValueRow(label = "Status", value = statusMessage)
        LabTextField(
            value = sampleText,
            onValueChange = onSampleTextChange,
            label = "Sample Text",
            singleLine = false,
        )
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Classify & Suggest",
                    onClick = onAnalyze,
                    icon = Icons.Default.Psychology,
                    style = LabActionStyle.FILLED,
                ),
                LabAction(
                    label = "Start Session",
                    onClick = onStartSession,
                    style = LabActionStyle.TONAL,
                ),
                LabAction(
                    label = "Log SelectionEvent",
                    onClick = onRecordSelectionEvent,
                    style = LabActionStyle.OUTLINED,
                ),
                LabAction(
                    label = "Destroy Session",
                    onClick = onDestroySession,
                    style = LabActionStyle.DESTRUCTIVE,
                ),
            ),
        )

        if (sessionSnapshot != null) {
            LabBooleanRow(
                label = "Session Active",
                enabled = sessionSnapshot.isActive,
                trueLabel = "Active",
                falseLabel = "Inactive",
            )
            LabBooleanRow(
                label = "Session Destroyed",
                enabled = sessionSnapshot.isDestroyed,
                trueLabel = "Destroyed",
                falseLabel = "Open",
            )
            LabKeyValueRow(
                label = "Widget Type",
                value = sessionSnapshot.widgetType,
                monospace = true,
            )
            LabKeyValueRow(
                label = "SelectionEvents Logged",
                value = sessionSnapshot.eventsLogged.toString(),
                monospace = true,
            )
            LabKeyValueRow(
                label = "Last Session Event",
                value = sessionSnapshot.lastEventSummary,
                maxLines = 2,
            )
        }

        if (summary != null) {
            LabKeyValueRow(
                label = "Analyzed Input",
                value = summary.inputText,
                maxLines = 2,
            )
            LabKeyValueRow(
                label = "Selection Range",
                value = summary.selectionRange,
                monospace = true,
            )
            LabKeyValueRow(
                label = "Entities",
                value = summary.detectedEntities.ifEmpty { listOf("None") }.joinToString(),
                maxLines = 3,
            )
            LabKeyValueRow(
                label = "Suggested Actions",
                value = summary.suggestedActions.ifEmpty { listOf("None") }.joinToString(),
                maxLines = 3,
            )
            LabKeyValueRow(
                label = "Generated Links",
                value = summary.generatedLinks.ifEmpty { listOf("None") }.joinToString(),
                maxLines = 3,
            )
            LabKeyValueRow(
                label = "Detected Languages",
                value = summary.detectedLanguages.ifEmpty { listOf("None") }.joinToString(),
                maxLines = 2,
            )
            LabKeyValueRow(
                label = "Conversation Replies",
                value = summary.conversationReplies.ifEmpty { listOf("None") }.joinToString(" | "),
                maxLines = 3,
            )
        }
    }
}

/** Interactive card for building and inspecting [android.app.assist.AssistContent] and [android.app.assist.AssistStructure]. */
@Composable
private fun AssistContentCard(
    assistUrl: String,
    onAssistUrlChange: (String) -> Unit,
    assistJsonLd: String,
    onAssistJsonLdChange: (String) -> Unit,
    contentSnapshot: AssistContentSnapshot?,
    structureSummary: AssistStructureSummary?,
    onInspect: () -> Unit,
) {
    LabSectionCard(
        title = "AssistContent & AssistStructure",
        subtitle = "android.app.assist",
        icon = Icons.Default.Assistant,
    ) {
        LabTextField(
            value = assistUrl,
            onValueChange = onAssistUrlChange,
            label = "Web URI",
        )
        LabTextField(
            value = assistJsonLd,
            onValueChange = onAssistJsonLdChange,
            label = "JSON-LD Structured Data",
            singleLine = false,
            monospace = true,
        )
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Build & Inspect Assist",
                    onClick = onInspect,
                    style = LabActionStyle.TONAL,
                ),
            ),
        )

        if (contentSnapshot != null) {
            LabKeyValueRow(
                label = "Intent URI",
                value = contentSnapshot.intentUri,
                monospace = true,
                copyable = true,
            )
            LabKeyValueRow(
                label = "Web URI",
                value = contentSnapshot.webUri,
                monospace = true,
            )
            LabBooleanRow(
                label = "App-Provided Intent",
                enabled = contentSnapshot.isAppProvidedIntent,
                trueLabel = "Yes",
                falseLabel = "No",
            )
            LabBooleanRow(
                label = "App-Provided Web URI",
                enabled = contentSnapshot.isAppProvidedWebUri,
                trueLabel = "Yes",
                falseLabel = "No",
            )
            LabBooleanRow(
                label = "Session Transfer URI (34+)",
                enabled = contentSnapshot.sessionTransferSupported,
                trueLabel = "Supported",
                falseLabel = "API <34",
            )
            LabKeyValueRow(
                label = "App Function Extra (36+)",
                value = contentSnapshot.appFunctionExtraKey,
                monospace = true,
            )
            LabCodeBlock(
                text = contentSnapshot.structuredData,
                title = "Structured Data (JSON-LD)",
            )
        }

        if (structureSummary != null) {
            LabKeyValueRow(
                label = "Structure Component",
                value = structureSummary.activityComponent,
                monospace = true,
            )
            LabKeyValueRow(
                label = "Window Nodes",
                value = structureSummary.windowNodeCount.toString(),
                monospace = true,
            )
            LabBooleanRow(
                label = "Home Activity",
                enabled = structureSummary.isHomeActivity,
                trueLabel = "Yes",
                falseLabel = "No",
            )
            LabKeyValueRow(
                label = "Acquisition Duration",
                value = "${structureSummary.acquisitionDurationMs} ms",
                monospace = true,
            )
        }
    }
}

/** Card probing [android.service.voice.VoiceInteractionService] constants and active status. */
@Composable
private fun VoiceInteractionCard(
    probe: VoiceInteractionProbe?,
    onProbe: () -> Unit,
) {
    LabSectionCard(
        title = "VoiceInteractionService",
        subtitle = "android.service.voice",
        icon = Icons.Default.RecordVoiceOver,
    ) {
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Probe Voice Service",
                    onClick = onProbe,
                    style = LabActionStyle.OUTLINED,
                ),
            ),
        )

        if (probe != null) {
            LabKeyValueRow(
                label = "SERVICE_INTERFACE",
                value = probe.serviceInterface,
                monospace = true,
                copyable = true,
            )
            LabKeyValueRow(
                label = "SERVICE_META_DATA",
                value = probe.serviceMetaData,
                monospace = true,
            )
            LabBooleanRow(
                label = "Self Active Voice Service",
                enabled = probe.isSelfActiveVoiceService,
                trueLabel = "Active",
                falseLabel = "Inactive",
            )
            LabBooleanRow(
                label = "VisibleActivityInfo (33+)",
                enabled = probe.supportsVisibleActivityInfo,
                trueLabel = "Supported",
                falseLabel = "API <33",
            )
            LabKeyValueRow(
                label = "Supported Voice Actions",
                value = probe.supportedVoiceActions.ifEmpty { listOf("None") }.joinToString(),
                maxLines = 3,
            )
            LabKeyValueRow(
                label = "onPrepareToShowSession",
                value = probe.prepareSessionSummary,
                monospace = true,
                maxLines = 2,
            )
            LabKeyValueRow(
                label = "setUiHints (30+)",
                value = probe.uiHintsSummary,
                maxLines = 2,
            )
        }
    }
}
