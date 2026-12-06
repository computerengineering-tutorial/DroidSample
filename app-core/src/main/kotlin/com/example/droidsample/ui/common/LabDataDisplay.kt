package com.example.droidsample.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors

/**
 * Semantic visual tone for badges, banners, metrics, and status indicators.
 */
enum class LabTone {
    /** Neutral muted surface styling. */
    NEUTRAL,

    /** Primary theme highlight styling. */
    PRIMARY,

    /** Informational status styling. */
    INFO,

    /** Positive / active / supported status styling. */
    SUCCESS,

    /** Caution / degraded / API-gated status styling. */
    WARNING,

    /** Failure / error / missing-permission status styling. */
    ERROR,
}

/**
 * Resolved container, content, and accent colors for a [LabTone].
 */
@Immutable
data class LabToneColors(
    val container: Color,
    val content: Color,
    val accent: Color,
)

/**
 * Resolves [tone] into theme-aware container, content, and accent colors.
 */
@Composable
fun resolveLabToneColors(tone: LabTone): LabToneColors {
    val scheme = MaterialTheme.colorScheme
    val droid = MaterialTheme.droidColors
    return when (tone) {
        LabTone.NEUTRAL -> LabToneColors(
            container = scheme.surfaceContainerHighest,
            content = scheme.onSurfaceVariant,
            accent = scheme.onSurfaceVariant,
        )
        LabTone.PRIMARY -> LabToneColors(
            container = scheme.primaryContainer,
            content = scheme.onPrimaryContainer,
            accent = scheme.primary,
        )
        LabTone.INFO -> LabToneColors(
            container = droid.infoContainer,
            content = droid.onInfoContainer,
            accent = droid.info,
        )
        LabTone.SUCCESS -> LabToneColors(
            container = droid.successContainer,
            content = droid.onSuccessContainer,
            accent = droid.success,
        )
        LabTone.WARNING -> LabToneColors(
            container = droid.warningContainer,
            content = droid.onWarningContainer,
            accent = droid.warning,
        )
        LabTone.ERROR -> LabToneColors(
            container = scheme.errorContainer,
            content = scheme.onErrorContainer,
            accent = scheme.error,
        )
    }
}

/**
 * Compact semantic status pill with optional leading icon.
 */
@Composable
fun LabStatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: LabTone = LabTone.NEUTRAL,
    icon: ImageVector? = null,
) {
    val colors = resolveLabToneColors(tone)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(DroidSpacing.badgeCorner),
        color = colors.container,
        contentColor = colors.content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Full-width two-column row displaying a [label] and [value], with optional monospace font,
 * semantic [tone] coloring, and tap-to-copy support.
 */
@Composable
fun LabKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    tone: LabTone? = null,
    copyable: Boolean = false,
    maxLines: Int = 2,
) {
    val context = LocalContext.current
    val valueColor = if (tone != null) {
        resolveLabToneColors(tone).accent
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val rowModifier = if (copyable) {
        modifier
            .fillMaxWidth()
            .clickable { copyToClipboard(context, label, value) }
            .padding(vertical = 2.dp)
    } else {
        modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.46f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier.weight(0.54f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
                fontWeight = FontWeight.Medium,
                color = valueColor,
                textAlign = TextAlign.End,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (copyable) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * Key-value capability row displaying a boolean flag as a semantic [LabStatusBadge].
 */
@Composable
fun LabBooleanRow(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    trueLabel: String = "Supported",
    falseLabel: String = "Unsupported",
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        LabStatusBadge(
            text = if (enabled) trueLabel else falseLabel,
            tone = if (enabled) LabTone.SUCCESS else LabTone.NEUTRAL,
        )
    }
}

/**
 * Single telemetry KPI item displayed inside [LabMetricGrid].
 *
 * @property label Short metric caption.
 * @property value Formatted metric readout.
 * @property icon Optional icon displayed above or beside the metric.
 * @property tone Visual tone applied to the tile container and value.
 */
data class LabMetric(
    val label: String,
    val value: String,
    val icon: ImageVector? = null,
    val tone: LabTone = LabTone.NEUTRAL,
)

/**
 * Responsive non-scrollable multi-column grid of [LabMetric] tiles safe inside any [LazyColumn].
 */
@Composable
fun LabMetricGrid(
    metrics: List<LabMetric>,
    modifier: Modifier = Modifier,
    columns: Int = 2,
) {
    if (metrics.isEmpty()) return
    val safeCols = columns.coerceAtLeast(1)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
    ) {
        metrics.chunked(safeCols).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
            ) {
                rowItems.forEach { metric ->
                    LabMetricTile(
                        metric = metric,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(safeCols - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Compact rounded tile for a single [LabMetric]. */
@Composable
private fun LabMetricTile(
    metric: LabMetric,
    modifier: Modifier = Modifier,
) {
    val colors = resolveLabToneColors(metric.tone)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
        color = colors.container,
        contentColor = colors.content,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (metric.icon != null) {
                Icon(
                    imageVector = metric.icon,
                    contentDescription = metric.label,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = metric.value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = metric.label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Monospace terminal-style log console with line count badge, copy button, and optional clear action.
 */
@Composable
fun LabLogConsole(
    title: String,
    logs: List<String>,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    maxHeight: Dp = 220.dp,
    emptyMessage: String = "No events recorded yet",
) {
    val context = LocalContext.current
    val droid = MaterialTheme.droidColors

    LabSectionCard(
        title = title,
        modifier = modifier,
        badge = { LabStatusBadge(text = "${logs.size}", tone = LabTone.NEUTRAL) },
        headerAction = {
            Row {
                if (logs.isNotEmpty()) {
                    IconButton(
                        onClick = { copyToClipboard(context, title, logs.joinToString("\n")) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy logs",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (onClear != null && logs.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Clear logs",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DroidSpacing.tileCorner),
            color = droid.terminalSurface,
            contentColor = droid.onTerminalSurface,
        ) {
            if (logs.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = droid.terminalMuted,
                    modifier = Modifier.padding(12.dp),
                )
            } else {
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxHeight)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        logs.forEach { entry ->
                            Text(
                                text = entry,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = droid.onTerminalSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Scrollable monospace payload, JSON, hex, or diagnostic text viewer with optional copy action.
 */
@Composable
fun LabCodeBlock(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    copyable: Boolean = true,
    maxHeight: Dp = 200.dp,
) {
    val context = LocalContext.current
    val droid = MaterialTheme.droidColors

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
        color = droid.terminalSurface,
        contentColor = droid.onTerminalSurface,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (!title.isNullOrBlank() || copyable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = droid.terminalMuted,
                    )
                    if (copyable && text.isNotBlank()) {
                        IconButton(
                            onClick = { copyToClipboard(context, title ?: "Payload", text) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy text",
                                tint = droid.terminalMuted,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
            SelectionContainer {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = droid.onTerminalSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState()),
                )
            }
        }
    }
}

/**
 * Renders a compact vertical list of [items] as [LabKeyValueRow] entries.
 */
@Composable
fun LabKeyValueList(
    vararg items: Pair<String, String>,
    monospace: Boolean = false,
    copyable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    LabKeyValueList(
        items = items.toList(),
        monospace = monospace,
        copyable = copyable,
        modifier = modifier,
    )
}

/**
 * Renders a list of label-value pairs as [LabKeyValueRow] entries with compact spacing.
 */
@Composable
fun LabKeyValueList(
    items: List<Pair<String, String>>,
    monospace: Boolean = false,
    copyable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (label, value) ->
            LabKeyValueRow(
                label = label,
                value = value,
                monospace = monospace,
                copyable = copyable,
            )
        }
    }
}

/**
 * Renders a compact vertical list of boolean capability flags as [LabBooleanRow] entries.
 */
@Composable
fun LabBooleanList(
    vararg items: Pair<String, Boolean>,
    trueLabel: String = "Supported",
    falseLabel: String = "Unsupported",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (label, enabled) ->
            LabBooleanRow(
                label = label,
                enabled = enabled,
                trueLabel = trueLabel,
                falseLabel = falseLabel,
            )
        }
    }
}

/**
 * Complete [LabSectionCard] displaying a compact [LabKeyValueList] of key-value pairs in one call.
 */
@Composable
fun LabInfoSection(
    title: String,
    vararg items: Pair<String, String>,
    subtitle: String? = null,
    icon: ImageVector? = null,
    tone: LabTone = LabTone.PRIMARY,
    monospace: Boolean = false,
    copyable: Boolean = false,
    badge: (@Composable () -> Unit)? = null,
    headerAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    LabSectionCard(
        title = title,
        subtitle = subtitle,
        icon = icon,
        tone = tone,
        badge = badge,
        headerAction = headerAction,
        modifier = modifier,
    ) {
        LabKeyValueList(items = items.toList(), monospace = monospace, copyable = copyable)
    }
}

/**
 * Complete [LabSectionCard] wrapping a responsive [LabMetricGrid] KPI header in one call.
 */
@Composable
fun LabMetricCard(
    title: String,
    metrics: List<LabMetric>,
    columns: Int = 2,
    subtitle: String? = null,
    icon: ImageVector? = null,
    badge: (@Composable () -> Unit)? = null,
    headerAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    LabSectionCard(
        title = title,
        subtitle = subtitle,
        icon = icon,
        badge = badge,
        headerAction = headerAction,
        modifier = modifier,
    ) {
        LabMetricGrid(metrics = metrics, columns = columns)
    }
}

/** Copies [text] into the system clipboard and shows a short confirmation toast. */
private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
