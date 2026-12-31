package com.example.droidsample.ui.documents

import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatTextdirectionRToL
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.documents.BidiAnalysisReport
import com.example.droidsample.documents.RichTextAndSpellCheckLab
import com.example.droidsample.documents.RichTextPreviewResult
import com.example.droidsample.documents.SpellCheckReport
import com.example.droidsample.documents.TranslationReport
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab showcasing `android.text.style.*` + [android.text.util.Linkify] rich-text
 * spans and [android.view.textservice.TextServicesManager] / [android.view.textservice.SpellCheckerSession].
 */
@Composable
internal fun RichTextSpellCheckTab(
    lab: RichTextAndSpellCheckLab,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var rawText by remember {
        mutableStateOf("Check https://developer.android.com, dev@example.com, +1-650-555-0199, or #droidsample.")
    }
    var customPattern by remember { mutableStateOf("#[A-Za-z0-9_]+") }
    var selectedPreset by remember { mutableStateOf(RichTextAndSpellCheckLab.LinkifyPreset.ALL) }
    var previewResult by remember(rawText, selectedPreset, customPattern) {
        mutableStateOf(lab.buildRichSpannablePreview(rawText, selectedPreset, customPattern))
    }

    var spellInput by remember { mutableStateOf("DroidSample teh speling chekcer test") }
    var spellReport by remember { mutableStateOf<SpellCheckReport?>(null) }

    var translationInput by remember { mutableStateOf("Hello from DroidSample") }
    var sourceLang by remember { mutableStateOf("en") }
    var targetLang by remember { mutableStateOf("es") }
    var translationReport by remember { mutableStateOf<TranslationReport?>(null) }

    var bidiInput by remember { mutableStateOf("DroidSample \u0645\u0631\u062d\u0628\u0627 2026") }
    var bidiReport by remember(bidiInput) { mutableStateOf(lab.inspectBidiText(bidiInput)) }
    val serviceMetadata = remember { lab.inspectServiceAndInspectorMetadata() }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Rich Text & Linkify",
                subtitle = "SpannableStringBuilder + android.text.style.* + Linkify",
                icon = Icons.Filled.TextFormat,
                badge = {
                    LabStatusBadge(
                        text = "${previewResult.spanCount} spans · ${previewResult.linkCount} links",
                        tone = LabTone.INFO,
                    )
                },
            ) {
                LabChipSelector(
                    options = RichTextAndSpellCheckLab.LinkifyPreset.entries,
                    selected = selectedPreset,
                    onSelect = { selectedPreset = it },
                    labelProvider = { it.label },
                    scrollable = true,
                )
                LabTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = "Input Text",
                    singleLine = false,
                )
                LabTextField(
                    value = customPattern,
                    onValueChange = { customPattern = it },
                    label = "Custom Linkify Regex",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Rebuild Spans",
                            style = LabActionStyle.FILLED,
                            onClick = {
                                previewResult = lab.buildRichSpannablePreview(rawText, selectedPreset, customPattern)
                            },
                        ),
                    ),
                )
                AndroidView(
                    factory = { ctx ->
                        TextView(ctx).apply {
                            movementMethod = LinkMovementMethod.getInstance()
                            textSize = 14f
                        }
                    },
                    update = { tv ->
                        tv.text = previewResult.spannedText
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
                LabKeyValueList(
                    "Total Spans" to "${previewResult.spanCount}",
                    "URLSpan Links" to "${previewResult.linkCount}",
                    "Breakdown" to previewResult.spanBreakdown,
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(
                title = "System Spell Checker",
                subtitle = "TextServicesManager & SpellCheckerSession",
                icon = Icons.Filled.Spellcheck,
            ) {
                LabTextField(
                    value = spellInput,
                    onValueChange = { spellInput = it },
                    label = "Text to Spell Check",
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Run Spell Check",
                            icon = Icons.Filled.Spellcheck,
                            style = LabActionStyle.FILLED,
                            enabled = spellInput.isNotBlank(),
                            onClick = {
                                lab.runSpellCheck(context, spellInput) { report ->
                                    spellReport = report
                                }
                            },
                        ),
                    ),
                )
                spellReport?.let { report ->
                    LabBooleanRow(
                        label = "Spell Checker Enabled",
                        enabled = report.isEnabled,
                        trueLabel = "Enabled",
                        falseLabel = "Disabled",
                    )
                    LabKeyValueList(
                        "Active Checker" to report.activeCheckerLabel,
                        "Enabled Checkers" to "${report.enabledCheckerCount}",
                        "Checked Tokens" to "${report.checkedWordCount}",
                        "Typos Detected" to "${report.typoCount}",
                        monospace = true,
                    )
                    LabCodeBlock(
                        text = report.suggestionsSummary,
                        title = "Suggestions Output",
                        maxHeight = 120.dp,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "On-Device Translation (API 31+)",
                subtitle = "TranslationManager, Translator & ViewTranslationRequest/Response",
                icon = Icons.Filled.Translate,
            ) {
                LabTextField(
                    value = translationInput,
                    onValueChange = { translationInput = it },
                    label = "Text to Translate",
                )
                LabTextField(
                    value = sourceLang,
                    onValueChange = { sourceLang = it },
                    label = "Source BCP-47 Language",
                    monospace = true,
                )
                LabTextField(
                    value = targetLang,
                    onValueChange = { targetLang = it },
                    label = "Target BCP-47 Language",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Translate & Probe Capabilities",
                            icon = Icons.Filled.Translate,
                            style = LabActionStyle.FILLED,
                            onClick = {
                                lab.runOnDeviceTranslation(
                                    context = context,
                                    text = translationInput,
                                    sourceLang = sourceLang.trim().ifBlank { "en" },
                                    targetLang = targetLang.trim().ifBlank { "es" },
                                ) { report ->
                                    translationReport = report
                                }
                            },
                        ),
                    ),
                )
                translationReport?.let { report ->
                    LabBooleanRow(
                        label = "TranslationManager API (31+)",
                        enabled = report.isApiSupported,
                        trueLabel = "Supported",
                        falseLabel = "API < 31",
                    )
                    LabKeyValueList(
                        "Language Pair" to "${report.sourceLanguage} -> ${report.targetLanguage}",
                        "Pair State" to report.capabilityStateLabel,
                        "Capabilities" to report.capabilitiesSummary,
                        "Translated Text" to report.translatedText,
                        "ViewTranslation Round-Trip" to report.viewTranslationRoundTripSummary,
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "BidiFormatter Inspector",
                subtitle = "RTL/LTR detection and Unicode directional wrapping",
                icon = Icons.AutoMirrored.Filled.FormatTextdirectionRToL,
            ) {
                LabTextField(
                    value = bidiInput,
                    onValueChange = { bidiInput = it },
                    label = "Bidirectional Sample Text",
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Analyze Directionality",
                            style = LabActionStyle.TONAL,
                            onClick = {
                                bidiReport = lab.inspectBidiText(bidiInput)
                            },
                        ),
                    ),
                )
                LabBooleanList(
                    "isRtlContext" to bidiReport.isRtlContext,
                    "isInputRtl" to bidiReport.isInputRtl,
                    trueLabel = "RTL",
                    falseLabel = "LTR",
                )
                LabKeyValueList(
                    "Input Text" to bidiReport.inputText,
                    "unicodeWrap()" to bidiReport.unicodeWrappedText,
                    monospace = true,
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "PrintService, SpellCheckerService & InspectionCompanion",
                subtitle = "Platform service interfaces & view inspector metadata",
                icon = Icons.Filled.Info,
                initialExpanded = false,
            ) {
                LabKeyValueList(
                    "PrintService.SERVICE_INTERFACE" to serviceMetadata.printServiceInterface,
                    "PrintService.SERVICE_META_DATA" to serviceMetadata.printServiceMetaData,
                    "SpellCheckerService.SERVICE_INTERFACE" to serviceMetadata.spellCheckerServiceInterface,
                    "InspectionCompanion" to serviceMetadata.inspectionCompanionType,
                    monospace = true,
                )
            }
        }
    }
}
