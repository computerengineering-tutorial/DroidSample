package com.example.droidsample.ui.identity

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.ClipboardEntrySnapshot
import com.example.droidsample.identity.ClipboardSecurityManager
import java.text.DateFormat
import java.util.Date

/**
 * Tab for observing clipboard changes and writing standard or sensitive clipboard entries.
 */
@OptIn(ExperimentalLayoutApi::class)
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
        if (isObserving) {
            clipboardManager.startObserving()
        } else {
            clipboardManager.stopObserving()
        }
        onDispose {
            clipboardManager.stopObserving()
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Sensitive Clipboard Security",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Copy text or URIs with ClipDescription.EXTRA_IS_SENSITIVE (API 33+), observe primary clip changes, and inspect redacted metadata.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Primary Clip Observer",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isObserving) "Listening to OnPrimaryClipChangedListener" else "Observer paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isObserving,
                        onCheckedChange = { isObserving = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Flag as Sensitive (EXTRA_IS_SENSITIVE)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                "API ${Build.VERSION.SDK_INT}: System clipboard preview will be masked"
                            } else {
                                "API ${Build.VERSION.SDK_INT}: EXTRA_IS_SENSITIVE requires API 33+"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isSensitive,
                        onCheckedChange = { isSensitive = it }
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Write to Primary Clipboard",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = clipLabel,
                    onValueChange = { clipLabel = it },
                    label = { Text("Clip Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = clipText,
                    onValueChange = { clipText = it },
                    label = { Text("Plain Text / Secret") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val copied = clipboardManager.copyText(
                            label = clipLabel.ifBlank { "Secret" },
                            text = clipText,
                            isSensitive = isSensitive
                        )
                        actionFeedback = if (copied) {
                            "copyText(isSensitive=$isSensitive) succeeded"
                        } else {
                            "copyText() failed: ClipboardManager unavailable"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Text")
                }

                OutlinedTextField(
                    value = clipUriText,
                    onValueChange = { clipUriText = it },
                    label = { Text("URI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val parsed = runCatching { Uri.parse(clipUriText.trim()) }.getOrNull()
                            if (parsed == null || clipUriText.isBlank()) {
                                actionFeedback = "Invalid URI"
                            } else {
                                val copied = clipboardManager.copyUri(
                                    label = clipLabel.ifBlank { "URI" },
                                    uri = parsed,
                                    isSensitive = isSensitive
                                )
                                actionFeedback = "copyUri(isSensitive=$isSensitive) -> $copied"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy URI")
                    }
                    OutlinedButton(
                        onClick = {
                            val cleared = clipboardManager.clearPrimaryClip()
                            actionFeedback = if (cleared) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    "clearPrimaryClip() cleared via API 28+ API"
                                } else {
                                    "clearPrimaryClip() overwrote with empty clip (API < 28)"
                                }
                            } else {
                                "clearPrimaryClip() failed"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            }
        }

        ClipboardSnapshotCard(
            title = "Live Clipboard StateFlow",
            snapshot = currentClip,
            onReadSnapshot = {
                manualSnapshot = clipboardManager.readCurrentSnapshot()
                actionFeedback = "readCurrentSnapshot() returned ${if (manualSnapshot == null) "null" else "entry"}"
            }
        )

        if (manualSnapshot != null) {
            ClipboardSnapshotCard(
                title = "Manual readCurrentSnapshot() Result",
                snapshot = manualSnapshot,
                onReadSnapshot = null
            )
        }

        if (actionFeedback != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = actionFeedback!!,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

/**
 * Card displaying a [ClipboardEntrySnapshot] and an optional manual refresh action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClipboardSnapshotCard(
    title: String,
    snapshot: ClipboardEntrySnapshot?,
    onReadSnapshot: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (snapshot?.isSensitive == true) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall
                )
                if (onReadSnapshot != null) {
                    OutlinedButton(onClick = onReadSnapshot) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Read Now")
                    }
                }
            }

            if (snapshot == null) {
                Text(
                    text = "Primary clipboard is empty or unavailable.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                StatusRow(
                    label = "isSensitive",
                    value = snapshot.isSensitive.toString(),
                    isHighlighted = snapshot.isSensitive
                )
                StatusRow(
                    label = "Timestamp",
                    value = snapshot.timestampMs?.let { ts ->
                        DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(ts))
                    } ?: "Unavailable (< API 26)"
                )
                Text(
                    text = "Preview: ${snapshot.textPreview ?: "(no text/uri item)"}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace
                )
                if (snapshot.mimeTypes.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        snapshot.mimeTypes.forEach { mime ->
                            AssistChip(
                                onClick = {},
                                label = { Text(mime) }
                            )
                        }
                    }
                }
            }
        }
    }
}
