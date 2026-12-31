package com.example.droidsample.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.theme.droidSpec
import kotlinx.coroutines.delay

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
 * Compact semantic status pill with optional leading icon and smooth tone/text transitions.
 */
@Composable
fun LabStatusBadge(
    text: String,
    tone: LabTone = LabTone.NEUTRAL,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val targetColors = resolveLabToneColors(tone)
    val containerColor by animateColorAsState(
        targetValue = targetColors.container,
        animationSpec = tween(durationMillis = 220),
        label = "badgeContainerColor",
    )
    val contentColor by animateColorAsState(
        targetValue = targetColors.content,
        animationSpec = tween(durationMillis = 220),
        label = "badgeContentColor",
    )
    val borderColor by animateColorAsState(
        targetValue = targetColors.accent.copy(alpha = if (tone == LabTone.NEUTRAL) 0.18f else 0.30f),
        animationSpec = tween(durationMillis = 220),
        label = "badgeBorderColor",
    )

    val spec = MaterialTheme.droidSpec
    Surface(
        modifier = modifier.animateContentSize(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ),
        shape = RoundedCornerShape(spec.badgeCorner),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(width = if (spec.useStrongBorder) 1.dp else 0.75.dp, color = borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                AnimatedContent(
                    targetState = icon,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.7f, animationSpec = spring(stiffness = Spring.StiffnessMedium)) +
                            fadeIn(tween(150)))
                            .togetherWith(scaleOut(targetScale = 0.7f) + fadeOut(tween(120)))
                    },
                    label = "badgeIcon",
                ) { targetIcon ->
                    Icon(
                        imageVector = targetIcon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            AnimatedContent(
                targetState = text,
                transitionSpec = {
                    (fadeIn(tween(160)) + slideInVertically(tween(160)) { it / 3 })
                        .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 3 })
                        .using(SizeTransform(clip = false))
                },
                label = "badgeText",
            ) { targetText ->
                Text(
                    text = targetText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Full-width two-column row displaying a [label] and [value], with optional monospace font,
 * semantic [tone] coloring, and tap-to-copy support with animated confirmation feedback.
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
    val haptic = LocalHapticFeedback.current
    val targetValueColor = if (tone != null) {
        resolveLabToneColors(tone).accent
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val valueColor by animateColorAsState(
        targetValue = targetValueColor,
        animationSpec = tween(220),
        label = "kvValueColor",
    )

    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1400L)
            copied = false
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (copyable && isPressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "kvRowScale",
    )
    val copiedBgColor by animateColorAsState(
        targetValue = if (copied) {
            MaterialTheme.droidColors.successContainer.copy(alpha = 0.45f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(200),
        label = "kvCopiedBg",
    )

    val rowModifier = modifier
        .fillMaxWidth()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(RoundedCornerShape(8.dp))
        .background(copiedBgColor)
        .then(
            if (copyable) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    copyToClipboard(context, label, value)
                    copied = true
                }
            } else {
                Modifier
            },
        )
        .padding(
            horizontal = if (copyable) 6.dp else 0.dp,
            vertical = 4.dp,
        )

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier.weight(0.55f),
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
                modifier = Modifier
                    .weight(1f, fill = false)
                    .animateContentSize(animationSpec = tween(180)),
            )
            if (copyable) {
                Spacer(modifier = Modifier.width(6.dp))
                AnimatedContent(
                    targetState = copied,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) +
                            fadeIn(tween(120)))
                            .togetherWith(scaleOut(targetScale = 0.6f) + fadeOut(tween(100)))
                    },
                    label = "kvCopyIcon",
                ) { isCopied ->
                    Icon(
                        imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = if (isCopied) "$label copied" else "Copy $label",
                        tint = if (isCopied) {
                            MaterialTheme.droidColors.success
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/**
 * Key-value capability row displaying a boolean flag as an animated semantic [LabStatusBadge].
 */
@Composable
fun LabBooleanRow(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    trueLabel: String = "Supported",
    falseLabel: String = "Unsupported",
) {
    val dotColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.droidColors.success
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        },
        animationSpec = tween(220),
        label = "boolDotColor",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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

/** Compact elevated rounded tile for a single [LabMetric] with icon badge and animated value ticker. */
@Composable
private fun LabMetricTile(
    metric: LabMetric,
    modifier: Modifier = Modifier,
) {
    val targetColors = resolveLabToneColors(metric.tone)
    val containerColor by animateColorAsState(
        targetValue = targetColors.container,
        animationSpec = tween(260),
        label = "metricContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = targetColors.content,
        animationSpec = tween(260),
        label = "metricContent",
    )
    val accentColor by animateColorAsState(
        targetValue = targetColors.accent,
        animationSpec = tween(260),
        label = "metricAccent",
    )
    val borderColor by animateColorAsState(
        targetValue = targetColors.accent.copy(alpha = if (metric.tone == LabTone.NEUTRAL) 0.16f else 0.28f),
        animationSpec = tween(260),
        label = "metricBorder",
    )

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            containerColor,
            containerColor.copy(alpha = 0.72f),
        ),
    )

    val spec = MaterialTheme.droidSpec
    Surface(
        modifier = modifier.animateContentSize(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        ),
        shape = RoundedCornerShape(spec.tileCorner),
        color = Color.Transparent,
        contentColor = contentColor,
        border = BorderStroke(width = if (spec.useStrongBorder) spec.cardBorderWidth else 0.75.dp, color = borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradientBrush)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (metric.icon != null) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = metric.icon,
                        contentDescription = metric.label,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            AnimatedContent(
                targetState = metric.value,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 })
                        .togetherWith(fadeOut(tween(130)) + slideOutVertically(tween(160)) { -it / 2 })
                        .using(SizeTransform(clip = false))
                },
                label = "metricValueTicker",
            ) { targetValue ->
                Text(
                    text = targetValue,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = metric.label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Monospace terminal-style log console with line count badge, animated copy/clear actions,
 * and automatic scroll-to-latest support.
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
    val scrollState = rememberScrollState()
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400L)
            copied = false
        }
    }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    LabSectionCard(
        title = title,
        modifier = modifier,
        badge = {
            LabStatusBadge(
                text = "${logs.size}",
                tone = if (logs.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL,
            )
        },
        headerAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (logs.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            copyToClipboard(context, title, logs.joinToString("\n"))
                            copied = true
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        AnimatedContent(
                            targetState = copied,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.65f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) +
                                    fadeIn(tween(120)))
                                    .togetherWith(scaleOut(targetScale = 0.65f) + fadeOut(tween(100)))
                            },
                            label = "logCopyIcon",
                        ) { isCopied ->
                            Icon(
                                imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = if (isCopied) "Logs copied" else "Copy logs",
                                tint = if (isCopied) droid.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        },
    ) {
        val spec = MaterialTheme.droidSpec
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(spec.tileCorner),
            color = droid.terminalSurface,
            contentColor = droid.onTerminalSurface,
            border = BorderStroke(
                width = if (spec.useStrongBorder) spec.cardBorderWidth else 0.75.dp,
                color = if (spec.useStrongBorder) MaterialTheme.colorScheme.outline.copy(alpha = 0.7f) else droid.terminalMuted.copy(alpha = 0.24f),
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Subtle terminal status strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF5F56).copy(alpha = 0.8f)),
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFFBD2E).copy(alpha = 0.8f)),
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF27C93F).copy(alpha = 0.8f)),
                        )
                    }
                    Text(
                        text = if (logs.isEmpty()) "idle" else "${logs.size} lines",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = droid.terminalMuted,
                        fontSize = 10.sp,
                    )
                }
                HorizontalDivider(color = droid.terminalMuted.copy(alpha = 0.16f))

                AnimatedContent(
                    targetState = logs.isEmpty(),
                    transitionSpec = { fadeIn(tween(200)).togetherWith(fadeOut(tween(150))) },
                    label = "logConsoleState",
                ) { isEmpty ->
                    if (isEmpty) {
                        Text(
                            text = "> $emptyMessage",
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
                                    .verticalScroll(scrollState)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                logs.forEachIndexed { index, entry ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "${index + 1}".padStart(2, '0'),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = droid.terminalMuted.copy(alpha = 0.5f),
                                        )
                                        Text(
                                            text = entry,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = droid.onTerminalSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Scrollable monospace payload, JSON, hex, or diagnostic text viewer with animated copy action.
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
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400L)
            copied = false
        }
    }

    val spec = MaterialTheme.droidSpec
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spec.tileCorner),
        color = droid.terminalSurface,
        contentColor = droid.onTerminalSurface,
        border = BorderStroke(
            width = if (spec.useStrongBorder) spec.cardBorderWidth else 0.75.dp,
            color = if (spec.useStrongBorder) MaterialTheme.colorScheme.outline.copy(alpha = 0.7f) else droid.terminalMuted.copy(alpha = 0.24f),
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!title.isNullOrBlank() || copyable) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f))
                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title.orEmpty().ifBlank { "PAYLOAD" },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp,
                        color = droid.terminalMuted,
                    )
                    if (copyable && text.isNotBlank()) {
                        IconButton(
                            onClick = {
                                copyToClipboard(context, title ?: "Payload", text)
                                copied = true
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            AnimatedContent(
                                targetState = copied,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.65f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) +
                                        fadeIn(tween(120)))
                                        .togetherWith(scaleOut(targetScale = 0.65f) + fadeOut(tween(100)))
                                },
                                label = "codeCopyIcon",
                            ) { isCopied ->
                                Icon(
                                    imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = if (isCopied) "Copied" else "Copy text",
                                    tint = if (isCopied) droid.success else droid.terminalMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = droid.terminalMuted.copy(alpha = 0.16f))
            }
            SelectionContainer {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = droid.onTerminalSurface,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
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
 * Renders a list of label-value pairs as [LabKeyValueRow] entries separated by subtle hairline dividers.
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
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, (label, value) ->
            LabKeyValueRow(
                label = label,
                value = value,
                monospace = monospace,
                copyable = copyable,
            )
            if (index < items.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                )
            }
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
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, (label, enabled) ->
            LabBooleanRow(
                label = label,
                enabled = enabled,
                trueLabel = trueLabel,
                falseLabel = falseLabel,
            )
            if (index < items.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                )
            }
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
