package com.example.droidsample.ui.documents

import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.documents.RichTextAndSpellCheckLab
import com.example.droidsample.documents.RichTextPreviewResult
import com.example.droidsample.documents.SpellCheckReport
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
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
    }
}
