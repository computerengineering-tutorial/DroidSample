package com.example.droidsample.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidSpec

/**
 * Visual button emphasis variants used by [LabAction].
 */
enum class LabActionStyle {
    /** High-emphasis filled primary button. */
    FILLED,

    /** Medium-emphasis filled tonal button. */
    TONAL,

    /** Medium-emphasis outlined button. */
    OUTLINED,

    /** Low-emphasis text button. */
    TEXT,

    /** Destructive error-colored action button. */
    DESTRUCTIVE,
}

/**
 * Declarative button descriptor for [LabActionRow].
 *
 * @property label Button caption.
 * @property onClick Click handler.
 * @property icon Optional leading icon.
 * @property style Visual button emphasis.
 * @property enabled Whether the button can be clicked.
 */
data class LabAction(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val style: LabActionStyle = LabActionStyle.FILLED,
    val enabled: Boolean = true,
)

/**
 * Responsive wrapping row of [LabAction] buttons with unified rounded sizing
 * and spring press-scale feedback.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabActionRow(
    actions: List<LabAction>,
    modifier: Modifier = Modifier,
) {
    if (actions.isEmpty()) return
    val buttonShape = RoundedCornerShape(MaterialTheme.droidSpec.buttonCorner)

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
    ) {
        actions.forEach { action ->
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (isPressed && action.enabled) 0.95f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "actionBtnScale",
            )
            val btnModifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            val content: @Composable () -> Unit = {
                if (action.icon != null) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(action.label, maxLines = 1, fontWeight = FontWeight.Medium)
            }

            when (action.style) {
                LabActionStyle.FILLED -> Button(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    shape = buttonShape,
                    interactionSource = interactionSource,
                    modifier = btnModifier,
                ) { content() }
                LabActionStyle.TONAL -> FilledTonalButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    shape = buttonShape,
                    interactionSource = interactionSource,
                    modifier = btnModifier,
                ) { content() }
                LabActionStyle.OUTLINED -> OutlinedButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    shape = buttonShape,
                    interactionSource = interactionSource,
                    modifier = btnModifier,
                ) { content() }
                LabActionStyle.TEXT -> TextButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    shape = buttonShape,
                    interactionSource = interactionSource,
                    modifier = btnModifier,
                ) { content() }
                LabActionStyle.DESTRUCTIVE -> Button(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    shape = buttonShape,
                    interactionSource = interactionSource,
                    modifier = btnModifier,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { content() }
            }
        }
    }
}

/**
 * Ultra-compact action strip rendered from label-callback pairs in a wrapping [FlowRow].
 */
@Composable
fun LabQuickActions(
    vararg actions: Pair<String, () -> Unit>,
    style: LabActionStyle = LabActionStyle.TONAL,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    LabActionRow(
        actions = actions.map { (label, onClick) -> LabAction(label, onClick, style = style, enabled = enabled) },
        modifier = modifier,
    )
}

/**
 * Generic single-selection [FilterChip] selector supporting either wrapping [FlowRow] or horizontal scroll
 * with smooth leading checkmark animation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> LabChipSelector(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
) {
    if (options.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val chipContent: @Composable (T) -> Unit = { option ->
        val isSelected = option == selected
        FilterChip(
            selected = isSelected,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(option)
            },
            shape = RoundedCornerShape(10.dp),
            leadingIcon = if (isSelected) {
                {
                    AnimatedVisibility(
                        visible = true,
                        enter = expandHorizontally() + fadeIn(tween(150)),
                        exit = shrinkHorizontally() + fadeOut(tween(120)),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                }
            } else {
                null
            },
            label = {
                Text(
                    text = labelProvider(option),
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                )
            },
        )
    }

    if (scrollable) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        ) {
            options.forEach { option -> chipContent(option) }
        }
    } else {
        FlowRow(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            options.forEach { option -> chipContent(option) }
        }
    }
}

/**
 * Generic multi-selection [FilterChip] selector rendered in a wrapping [FlowRow] with checkmark animation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> LabMultiChipSelector(
    options: List<T>,
    selected: Set<T>,
    onToggle: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
    ) {
        options.forEach { option ->
            val isSelected = option in selected
            FilterChip(
                selected = isSelected,
                onClick = { onToggle(option) },
                shape = RoundedCornerShape(10.dp),
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
                label = {
                    Text(
                        text = labelProvider(option),
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
            )
        }
    }
}

/**
 * Compact dropdown selector button with rotating chevron, border highlight, and selected checkmark.
 */
@Composable
fun <T> LabDropdownSelector(
    label: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dropdownArrow",
    )
    val borderColor by animateColorAsState(
        targetValue = if (expanded) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        },
        animationSpec = tween(180),
        label = "dropdownBorder",
    )

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DroidSpacing.tileCorner),
            border = BorderStroke(if (expanded) 1.5.dp else 1.dp, borderColor),
        ) {
            Text(
                text = "$label: ${labelProvider(selected)}",
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select $label",
                modifier = Modifier.graphicsLayer { rotationZ = arrowRotation },
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(DroidSpacing.tileCorner),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = labelProvider(option),
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * Standardized slider control displaying a [label], animated monospace [valueText] badge,
 * and interactive [Slider].
 */
@Composable
fun LabLabeledSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueText: String,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            LabStatusBadge(text = valueText, tone = if (enabled) LabTone.PRIMARY else LabTone.NEUTRAL)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Standardized boolean toggle row with whole-row toggle ergonomics, optional [subtitle],
 * and Material 3 [Switch] with animated check thumb icon.
 */
@Composable
fun LabSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val titleColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            checked -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "switchTitleColor",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { newVal ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(newVal)
                },
            )
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = titleColor,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = if (checked) {
                {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                }
            } else {
                null
            },
        )
    }
}

/**
 * Compact vertical stack of [LabSwitchRow] toggles from `(title, checked, onCheckedChange)` triples.
 */
@Composable
fun LabSwitchList(
    vararg items: Triple<String, Boolean, (Boolean) -> Unit>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
    ) {
        items.forEach { (title, checked, onChange) ->
            LabSwitchRow(title = title, checked = checked, onCheckedChange = onChange)
        }
    }
}

/**
 * Standardized [OutlinedTextField] with crisp surface fill, consistent shape,
 * and optional monospace input styling.
 */
@Composable
fun LabTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    monospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        enabled = enabled,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        textStyle = TextStyle(
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
}

/**
 * Standardized input-and-execute section card combining a [LabTextField] and animated primary button.
 */
@Composable
fun LabCommandCard(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    fieldLabel: String,
    buttonLabel: String,
    onExecute: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    placeholder: String? = null,
    monospace: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    extraContent: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "commandBtnScale",
    )

    LabSectionCard(
        title = title,
        subtitle = subtitle,
        icon = icon,
        modifier = modifier,
    ) {
        LabTextField(
            value = value,
            onValueChange = onValueChange,
            label = fieldLabel,
            placeholder = placeholder,
            monospace = monospace,
            enabled = enabled,
        )
        extraContent?.invoke()
        Button(
            onClick = onExecute,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        ) { Text(buttonLabel, fontWeight = FontWeight.Medium) }
    }
}

/**
 * Semantic status/outcome banner with icon halo, smooth tone animations, optional title,
 * message, and optional action button.
 */
@Composable
fun LabBanner(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    tone: LabTone = LabTone.INFO,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val targetColors = resolveLabToneColors(tone)
    val containerColor by animateColorAsState(
        targetValue = targetColors.container,
        animationSpec = tween(240),
        label = "bannerContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = targetColors.content,
        animationSpec = tween(240),
        label = "bannerContent",
    )
    val accentColor by animateColorAsState(
        targetValue = targetColors.accent,
        animationSpec = tween(240),
        label = "bannerAccent",
    )
    val resolvedIcon = icon ?: when (tone) {
        LabTone.SUCCESS -> Icons.Default.CheckCircle
        LabTone.WARNING -> Icons.Default.WarningAmber
        LabTone.ERROR -> Icons.Default.ErrorOutline
        else -> Icons.Default.Info
    }

    val spec = MaterialTheme.droidSpec
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        shape = RoundedCornerShape(spec.tileCorner),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(
            width = if (spec.useStrongBorder) spec.cardBorderWidth else 0.75.dp,
            color = accentColor.copy(alpha = if (spec.useStrongBorder) 0.7f else 0.28f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DroidSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = resolvedIcon,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.65f, animationSpec = spring(stiffness = Spring.StiffnessMedium)) +
                            fadeIn(tween(150)))
                            .togetherWith(scaleOut(targetScale = 0.65f) + fadeOut(tween(120)))
                    },
                    label = "bannerIcon",
                ) { targetIcon ->
                    Icon(
                        imageVector = targetIcon,
                        contentDescription = title ?: tone.name,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
