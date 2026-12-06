package com.example.droidsample.ui.common

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.theme.DroidSpacing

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
 * Responsive wrapping row of [LabAction] buttons with unified sizing and spacing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabActionRow(
    actions: List<LabAction>,
    modifier: Modifier = Modifier,
) {
    if (actions.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
    ) {
        actions.forEach { action ->
            val content: @Composable () -> Unit = {
                if (action.icon != null) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(action.label, maxLines = 1)
            }

            when (action.style) {
                LabActionStyle.FILLED -> Button(onClick = action.onClick, enabled = action.enabled) { content() }
                LabActionStyle.TONAL -> FilledTonalButton(onClick = action.onClick, enabled = action.enabled) { content() }
                LabActionStyle.OUTLINED -> OutlinedButton(onClick = action.onClick, enabled = action.enabled) { content() }
                LabActionStyle.TEXT -> TextButton(onClick = action.onClick, enabled = action.enabled) { content() }
                LabActionStyle.DESTRUCTIVE -> Button(
                    onClick = action.onClick,
                    enabled = action.enabled,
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
 * Generic single-selection [FilterChip] selector supporting either wrapping [FlowRow] or horizontal scroll.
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
    if (scrollable) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(labelProvider(option)) },
                )
            }
        }
    } else {
        FlowRow(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(labelProvider(option)) },
                )
            }
        }
    }
}

/**
 * Generic multi-selection [FilterChip] selector rendered in a wrapping [FlowRow].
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
            FilterChip(
                selected = option in selected,
                onClick = { onToggle(option) },
                label = { Text(labelProvider(option)) },
            )
        }
    }
}

/**
 * Compact dropdown selector button with [DropdownMenu] for choosing one item from [options].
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
    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DroidSpacing.tileCorner),
        ) {
            Text(text = "$label: ${labelProvider(selected)}", modifier = Modifier.weight(1f))
            Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "Select $label")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(labelProvider(option)) },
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
 * Standardized slider control displaying a [label], monospace [valueText] badge, and interactive [Slider].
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
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            LabStatusBadge(text = valueText, tone = LabTone.PRIMARY)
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
 * Standardized boolean toggle row with [title], optional [subtitle], and Material 3 [Switch].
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
    Row(
        modifier = modifier.fillMaxWidth(),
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
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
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
 * Standardized [OutlinedTextField] with consistent shape and optional monospace input styling.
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
        textStyle = TextStyle(
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
}

/**
 * Standardized input-and-execute section card combining a [LabTextField] and primary action button.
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
            modifier = Modifier.fillMaxWidth(),
        ) { Text(buttonLabel) }
    }
}

/**
 * Semantic status/outcome banner with icon, optional title, message, and optional action button.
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
    val colors = resolveLabToneColors(tone)
    val resolvedIcon = icon ?: when (tone) {
        LabTone.SUCCESS -> Icons.Default.CheckCircle
        LabTone.WARNING -> Icons.Default.WarningAmber
        LabTone.ERROR -> Icons.Default.ErrorOutline
        else -> Icons.Default.Info
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
        color = colors.container,
        contentColor = colors.content,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DroidSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = resolvedIcon,
                contentDescription = title ?: tone.name,
                tint = colors.content,
                modifier = Modifier.size(20.dp),
            )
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
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
