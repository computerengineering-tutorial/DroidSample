package com.example.droidsample.ui.common

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DensityMedium
import androidx.compose.material.icons.filled.DensitySmall
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.theme.AppThemeStyle
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.DroidThemeConfig
import com.example.droidsample.theme.LabDensity
import com.example.droidsample.theme.PrimaryDark
import com.example.droidsample.theme.PrimaryLight
import com.example.droidsample.theme.SecondaryDark
import com.example.droidsample.theme.SecondaryLight
import com.example.droidsample.theme.TertiaryDark
import com.example.droidsample.theme.TertiaryLight

/**
 * Interactive Material 3 bottom sheet allowing users to preview and switch live between
 * all 8 [AppThemeStyle] themes, light/dark/system mode, and dynamic color.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeConfigSheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeTheme = DroidThemeConfig.currentTheme
    val darkOverride = DroidThemeConfig.darkModeOverride
    val activeDensity = DroidThemeConfig.density
    val effectiveDark = darkOverride ?: isSystemInDarkTheme()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DroidSpacing.lg)
                .padding(bottom = DroidSpacing.xxl),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.lg),
        ) {
            // Sheet header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Theme Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${AppThemeStyle.entries.size} styles • Live preview",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                LabStatusBadge(
                    text = "${activeTheme.emoji} ${activeTheme.displayName}",
                    tone = LabTone.PRIMARY,
                )
            }

            // Brightness mode selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                ) {
                    ThemeModeChip(
                        label = "System",
                        icon = Icons.Default.BrightnessAuto,
                        selected = darkOverride == null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            DroidThemeConfig.setDarkMode(null, context)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeModeChip(
                        label = "Light",
                        icon = Icons.Default.LightMode,
                        selected = darkOverride == false,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            DroidThemeConfig.setDarkMode(false, context)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeModeChip(
                        label = "Dark",
                        icon = Icons.Default.DarkMode,
                        selected = darkOverride == true,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            DroidThemeConfig.setDarkMode(true, context)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // UI Density selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "UI Density",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                ) {
                    ThemeModeChip(
                        label = "Cozy",
                        icon = Icons.Default.DensityMedium,
                        selected = activeDensity == LabDensity.COZY,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            DroidThemeConfig.setDensity(LabDensity.COZY, context)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeModeChip(
                        label = "Compact",
                        icon = Icons.Default.DensitySmall,
                        selected = activeDensity == LabDensity.COMPACT,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            DroidThemeConfig.setDensity(LabDensity.COMPACT, context)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Dynamic color toggle (only relevant for MATERIAL on Android 12+)
            AnimatedVisibility(
                visible = activeTheme == AppThemeStyle.MATERIAL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Surface(
                    shape = RoundedCornerShape(DroidSpacing.tileCorner),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    LabSwitchRow(
                        title = "Dynamic Wallpaper Color",
                        subtitle = "Adapt Material colors to your wallpaper",
                        checked = DroidThemeConfig.useDynamicColor,
                        onCheckedChange = { DroidThemeConfig.setDynamicColor(it, context) },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // 8 Theme cards in 2-column grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose Theme",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppThemeStyle.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { style ->
                            ThemePreviewCard(
                                style = style,
                                selected = style == activeTheme,
                                darkPreview = effectiveDark,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    DroidThemeConfig.setTheme(style, context)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(200),
        label = "modeChipBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "modeChipContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        },
        animationSpec = tween(200),
        label = "modeChipBorder",
    )

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        contentColor = contentColor,
        border = BorderStroke(if (selected) 1.5.dp else 0.75.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

private data class ThemeSwatch(
    val bg: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val cornerDp: Int,
)

private fun previewSwatch(style: AppThemeStyle, dark: Boolean): ThemeSwatch = when (style) {
    AppThemeStyle.MATERIAL -> if (dark) {
        ThemeSwatch(Color(0xFF111318), PrimaryDark, SecondaryDark, TertiaryDark, 14)
    } else {
        ThemeSwatch(Color(0xFFF8FAFE), PrimaryLight, SecondaryLight, TertiaryLight, 14)
    }
    AppThemeStyle.SKETCHY -> if (dark) {
        ThemeSwatch(Color(0xFF1E1B16), Color(0xFFFFD166), Color(0xFFFF9B85), Color(0xFFA8DADC), 5)
    } else {
        ThemeSwatch(Color(0xFFFDF8EE), Color(0xFF1D4E89), Color(0xFFC8553D), Color(0xFF4F772D), 5)
    }
    AppThemeStyle.CYBERPUNK -> if (dark) {
        ThemeSwatch(Color(0xFF0A0A12), Color(0xFFFFE600), Color(0xFFFF2A85), Color(0xFF00F0FF), 3)
    } else {
        ThemeSwatch(Color(0xFFF4F3FF), Color(0xFFD9006C), Color(0xFF008B99), Color(0xFF5D2BFF), 3)
    }
    AppThemeStyle.NEOBRUTALISM -> if (dark) {
        ThemeSwatch(Color(0xFF121212), Color(0xFFA3E635), Color(0xFFFF6B35), Color(0xFF38BDF8), 4)
    } else {
        ThemeSwatch(Color(0xFFFFFBEB), Color(0xFF2563EB), Color(0xFFFF5E5B), Color(0xFF22C55E), 4)
    }
    AppThemeStyle.TERMINAL -> if (dark) {
        ThemeSwatch(Color(0xFF050805), Color(0xFF39FF14), Color(0xFF00E5A3), Color(0xFFFFB000), 2)
    } else {
        ThemeSwatch(Color(0xFFF0F7F0), Color(0xFF0B6E2F), Color(0xFF0E7466), Color(0xFFB36B00), 2)
    }
    AppThemeStyle.GLASSMORPHIC -> if (dark) {
        ThemeSwatch(Color(0xFF0E1628), Color(0xFF93C5FD), Color(0xFFC4B5FD), Color(0xFF67E8F9), 20)
    } else {
        ThemeSwatch(Color(0xFFEFF6FF), Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFF0891B2), 20)
    }
    AppThemeStyle.SUNSET_RETRO -> if (dark) {
        ThemeSwatch(Color(0xFF1A1024), Color(0xFFFF8A65), Color(0xFFFFC15E), Color(0xFFB388EB), 12)
    } else {
        ThemeSwatch(Color(0xFFFFF5EE), Color(0xFFD94F30), Color(0xFFC97B00), Color(0xFF7B4CA0), 12)
    }
    AppThemeStyle.NORDIC_MINIMAL -> if (dark) {
        ThemeSwatch(Color(0xFF2E3440), Color(0xFF88C0D0), Color(0xFFA3BE8C), Color(0xFFB48EAD), 9)
    } else {
        ThemeSwatch(Color(0xFFF5F7FA), Color(0xFF3B5F73), Color(0xFF55705A), Color(0xFF7D6178), 9)
    }
}

@Composable
private fun ThemePreviewCard(
    style: AppThemeStyle,
    selected: Boolean,
    darkPreview: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val swatch = remember(style, darkPreview) { previewSwatch(style, darkPreview) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "themeCardScale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(200),
        label = "themeCardBorder",
    )
    val shape = RoundedCornerShape(swatch.cornerDp.dp)

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = borderColor,
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Mini swatch bar showing background + 3 accent dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape((swatch.cornerDp - 2).coerceAtLeast(2).dp))
                    .background(swatch.bg)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(swatch.primary))
                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(swatch.secondary))
                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(swatch.tertiary))
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${style.emoji} ${style.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = style.description,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
