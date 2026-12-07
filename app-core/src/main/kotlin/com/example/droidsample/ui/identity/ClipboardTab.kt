package com.example.droidsample.ui.identity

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
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/** Tab for observing clipboard changes and writing standard or sensitive clipboard entries. */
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
                message = "Copy text or URIs with ClipDescription.EXTRA_IS_SENSITIVE (API 33+), observe primary clip changes, and inspect redacted metadata.",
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
                            actionFeedback = if (copied) "copyText(isSensitive=$isSensitive) succeeded" else "copyText() failed: ClipboardManager unavailable"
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
                                "copyUri(isSensitive=$isSensitive) -> ${clipboardManager.copyUri(label = clipLabel.ifBlank { "URI" }, uri = parsed, isSensitive = isSensitive)}"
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
            ClipboardSnapshotCard(
                title = "Live Clipboard StateFlow",
                snapshot = currentClip,
                onReadSnapshot = {
                    manualSnapshot = clipboardManager.readCurrentSnapshot()
                    actionFeedback = "readCurrentSnapshot() returned ${if (manualSnapshot == null) "null" else "entry"}"
                },
            )
        }

        if (manualSnapshot != null) {
            item {
                ClipboardSnapshotCard(title = "Manual readCurrentSnapshot() Result", snapshot = manualSnapshot, onReadSnapshot = null)
            }
        }

        actionFeedback?.let { feedback ->
            item { LabBanner(message = feedback, tone = LabTone.INFO) }
        }
    }
}

/** Card displaying a [ClipboardEntrySnapshot] and an optional manual refresh action. */
@Composable
private fun ClipboardSnapshotCard(
    title: String,
    snapshot: ClipboardEntrySnapshot?,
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
            LabBooleanRow("isSensitive", snapshot.isSensitive, trueLabel = "true", falseLabel = "false")
            LabKeyValueList(
                "Timestamp" to (snapshot.timestampMs?.let { LabFormatters.formatTimestamp(it) } ?: "Unavailable (< API 26)"),
                "MIME Types" to (snapshot.mimeTypes.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None"),
                monospace = true,
            )
            LabCodeBlock(snapshot.textPreview ?: "(no text/uri item)", title = "Preview")
        }
    }
}
