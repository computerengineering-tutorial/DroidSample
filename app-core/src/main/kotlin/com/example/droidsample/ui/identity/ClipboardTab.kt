package com.example.droidsample.ui.identity

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.ClipboardEntrySnapshot
import com.example.droidsample.identity.ClipboardSecurityManager
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/** Tab for observing clipboard changes and writing standard, HTML, Intent, URI, or sensitive clipboard entries. */
@Composable
internal fun ClipboardTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboardManager = remember(context) { ClipboardSecurityManager(context) }
    val currentClip by clipboardManager.currentClip.collectAsStateWithLifecycle()

    var isObserving by rememberSaveable { mutableStateOf(true) }
    var clipLabel by rememberSaveable { mutableStateOf("One-Time Passcode") }
    var clipText by rememberSaveable { mutableStateOf("847291") }
    var clipUriText by rememberSaveable { mutableStateOf("https://example.com/auth?token=demo") }
    var isSensitive by rememberSaveable { mutableStateOf(true) }
    var selectedMime by rememberSaveable { mutableStateOf("text/*") }
    var manualSnapshot by remember { mutableStateOf<ClipboardEntrySnapshot?>(null) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    DisposableEffect(clipboardManager, isObserving) {
        if (isObserving) clipboardManager.startObserving() else clipboardManager.stopObserving()
        onDispose { clipboardManager.stopObserving() }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabBanner(
                title = "Sensitive Clipboard Security",
                message = "Copy text, HTML, Intents, URIs, or multi-item clips with EXTRA_IS_SENSITIVE (API 33+) and inspect classification/MIME metadata.",
                tone = LabTone.INFO,
                icon = Icons.Default.ContentPaste,
            )
        }

        item {
            LabSectionCard(
                title = "Observer & Sensitivity Flags",
                subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    "API ${Build.VERSION.SDK_INT}: System clipboard preview will be masked"
                } else {
                    "API ${Build.VERSION.SDK_INT}: EXTRA_IS_SENSITIVE requires API 33+"
                },
            ) {
                LabSwitchList(
                    Triple("Primary Clip Observer", isObserving) { isObserving = it },
                    Triple("Flag as Sensitive (EXTRA_IS_SENSITIVE)", isSensitive) { isSensitive = it },
                )
            }
        }

        item {
            LabSectionCard(title = "Write to Primary Clipboard") {
                LabTextField(clipLabel, { clipLabel = it }, "Clip Label")
                LabTextField(clipText, { clipText = it }, "Plain Text / Secret")
                LabActionRow(
                    listOf(
                        LabAction("Copy Text", icon = Icons.Default.ContentCopy, onClick = {
                            val copied = clipboardManager.copyText(
                                label = clipLabel.ifBlank { "Secret" },
                                text = clipText,
                                isSensitive = isSensitive,
                            )
                            actionFeedback = if (copied) "copyText(isSensitive=$isSensitive) succeeded" else "copyText() failed"
                        }),
                        LabAction("Copy HTML", style = LabActionStyle.OUTLINED, onClick = {
                            val ok = clipboardManager.copyHtmlText(
                                label = clipLabel.ifBlank { "HTML" },
                                plainText = clipText,
                                htmlText = "<b>$clipText</b>",
                                isSensitive = isSensitive,
                            )
                            actionFeedback = "copyHtmlText() -> $ok"
                        }),
                        LabAction("Copy Multi-Item", style = LabActionStyle.OUTLINED, onClick = {
                            val ok = clipboardManager.copyMultiItemText(
                                label = clipLabel.ifBlank { "Multi" },
                                primaryText = clipText,
                                secondaryText = "Backup: $clipText",
                                isSensitive = isSensitive,
                            )
                            actionFeedback = "copyMultiItemText(addItem) -> $ok"
                        }),
                        LabAction("Copy Intent", style = LabActionStyle.OUTLINED, onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clipUriText.trim().ifBlank { "https://example.com" }))
                            val ok = clipboardManager.copyIntent(
                                label = clipLabel.ifBlank { "Intent" },
                                intent = intent,
                                isSensitive = isSensitive,
                            )
                            actionFeedback = "copyIntent() -> $ok"
                        }),
                    ),
                )
                LabTextField(clipUriText, { clipUriText = it }, "URI", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Copy URI", icon = Icons.Default.Link, style = LabActionStyle.OUTLINED, onClick = {
                            val parsed = runCatching { Uri.parse(clipUriText.trim()) }.getOrNull()
                            actionFeedback = if (parsed == null || clipUriText.isBlank()) {
                                "Invalid URI"
                            } else {
                                "copyUri(raw=false) -> ${clipboardManager.copyUri(label = clipLabel.ifBlank { "URI" }, uri = parsed, isSensitive = isSensitive, raw = false)}"
                            }
                        }),
                        LabAction("Copy Raw URI", style = LabActionStyle.OUTLINED, onClick = {
                            val parsed = runCatching { Uri.parse(clipUriText.trim()) }.getOrNull()
                            actionFeedback = if (parsed == null || clipUriText.isBlank()) {
                                "Invalid URI"
                            } else {
                                "copyUri(raw=true) -> ${clipboardManager.copyUri(label = clipLabel.ifBlank { "RawURI" }, uri = parsed, isSensitive = isSensitive, raw = true)}"
                            }
                        }),
                        LabAction("Clear", icon = Icons.Default.DeleteSweep, style = LabActionStyle.DESTRUCTIVE, onClick = {
                            val cleared = clipboardManager.clearPrimaryClip()
                            actionFeedback = when {
                                !cleared -> "clearPrimaryClip() failed"
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> "clearPrimaryClip() cleared via API 28+ API"
                                else -> "clearPrimaryClip() overwrote with empty clip (API < 28)"
                            }
                        }),
                    ),
                )
            }
        }

        item {
            val mimeOptions = remember(clipboardManager) {
                listOf("text/*") + clipboardManager.standardMimeTypes()
            }
            LabSectionCard(title = "MIME Type Inspector & Filter") {
                LabChipSelector(
                    options = mimeOptions,
                    selected = selectedMime,
                    onSelect = { selectedMime = it },
                    labelProvider = { it },
                    scrollable = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("hasMimeType", style = LabActionStyle.TONAL, onClick = {
                            actionFeedback = "hasMimeType($selectedMime) -> ${clipboardManager.hasMimeType(selectedMime)}"
                        }),
                        LabAction("filterMimeTypes", style = LabActionStyle.OUTLINED, onClick = {
                            val matches = clipboardManager.filterMimeTypes(selectedMime)
                            actionFeedback = "filterMimeTypes($selectedMime) -> $matches"
                        }),
                        LabAction("compareMimeTypes", style = LabActionStyle.OUTLINED, onClick = {
                            val first = currentClip?.mimeTypes?.firstOrNull() ?: "text/plain"
                            actionFeedback = "compareMimeTypes($first, $selectedMime) -> ${clipboardManager.compareMimeTypes(first, selectedMime)}"
                        }),
                    ),
                )
            }
        }

        item {
            ClipboardSnapshotCard(
                title = "Live Clipboard StateFlow",
                snapshot = currentClip,
                classificationLabel = clipboardManager.classificationStatusLabel(currentClip?.classificationStatus),
                onReadSnapshot = {
                    manualSnapshot = clipboardManager.readCurrentSnapshot()
                    actionFeedback = "readCurrentSnapshot() returned ${if (manualSnapshot == null) "null" else "entry"}"
                },
            )
        }

        if (manualSnapshot != null) {
            item {
                ClipboardSnapshotCard(
                    title = "Manual readCurrentSnapshot() Result",
                    snapshot = manualSnapshot,
                    classificationLabel = clipboardManager.classificationStatusLabel(manualSnapshot?.classificationStatus),
                    onReadSnapshot = null,
                )
            }
        }

        actionFeedback?.let { feedback ->
            item { LabBanner(message = feedback, tone = LabTone.INFO) }
        }
    }
}

/** Card displaying all fields of a [ClipboardEntrySnapshot] and an optional manual refresh action. */
@Composable
private fun ClipboardSnapshotCard(
    title: String,
    snapshot: ClipboardEntrySnapshot?,
    classificationLabel: String,
    onReadSnapshot: (() -> Unit)?,
) {
    val tone = if (snapshot?.isSensitive == true) LabTone.WARNING else LabTone.NEUTRAL
    LabSectionCard(
        title = title,
        tone = tone,
        badge = snapshot?.let { { LabStatusBadge(if (it.isSensitive) "Sensitive" else "Standard", tone) } },
        headerAction = onReadSnapshot?.let { action ->
            { IconButton(onClick = action) { Icon(Icons.Default.Refresh, contentDescription = "Read Now") } }
        },
    ) {
        if (snapshot == null) {
            LabBanner("Primary clipboard is empty or unavailable.", tone = LabTone.NEUTRAL)
        } else {
            LabBooleanList(
                "hasPrimaryClip" to snapshot.hasPrimaryClip,
                "hasText" to snapshot.hasText,
                "isSensitive" to snapshot.isSensitive,
                "isStyledText" to snapshot.isStyledText,
                "isRemoteDevice" to snapshot.isRemoteDevice,
                trueLabel = "true",
                falseLabel = "false",
            )
            LabKeyValueList(
                "Label" to (snapshot.label ?: "None"),
                "Timestamp" to (snapshot.timestampMs?.let { LabFormatters.formatTimestamp(it) } ?: "Unavailable (< API 26)"),
                "Classification" to classificationLabel,
                "Email Confidence (API 31+)" to (snapshot.confidenceScoreEmail?.let { "%.2f".format(it) } ?: "N/A"),
                "MIME Types" to (snapshot.mimeTypes.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None"),
                monospace = true,
            )
            LabCodeBlock(snapshot.textPreview ?: "(no text/uri item)", title = "Preview")
        }
    }
}
