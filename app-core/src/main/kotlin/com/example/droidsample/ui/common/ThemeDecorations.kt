package com.example.droidsample.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.droidsample.theme.AppThemeStyle
import com.example.droidsample.theme.droidSpec

/**
 * Adds signature theme-specific card embellishments:
 * - [AppThemeStyle.NEOBRUTALISM]: sharp solid offset drop shadow.
 * - [AppThemeStyle.CYBERPUNK] / [AppThemeStyle.TERMINAL]: subtle outer edge glow.
 */
fun Modifier.themeCardDecoration(corner: Dp? = null): Modifier = composed {
    val spec = MaterialTheme.droidSpec
    val resolvedCorner = corner ?: spec.cardCorner
    val shadowColor = when (spec.style) {
        AppThemeStyle.NEOBRUTALISM -> MaterialTheme.colorScheme.outline
        AppThemeStyle.CYBERPUNK -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
        AppThemeStyle.TERMINAL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        else -> Color.Transparent
    }

    if (shadowColor == Color.Transparent) {
        this
    } else {
        this.drawBehind {
            val radiusPx = resolvedCorner.toPx()
            when (spec.style) {
                AppThemeStyle.NEOBRUTALISM -> {
                    val offsetPx = 4.dp.toPx()
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    )
                }
                AppThemeStyle.CYBERPUNK, AppThemeStyle.TERMINAL -> {
                    val glowPx = 2.dp.toPx()
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(-glowPx, -glowPx),
                        size = Size(size.width + glowPx * 2, size.height + glowPx * 2),
                        cornerRadius = CornerRadius(radiusPx + glowPx, radiusPx + glowPx),
                    )
                }
                else -> Unit
            }
        }
    }
}

/**
 * Draws a whisper-light theme-specific canvas texture behind screens:
 * - [AppThemeStyle.SKETCHY]: faint horizontal ruled notebook lines.
 * - [AppThemeStyle.CYBERPUNK]: faint futuristic blueprint grid.
 * - [AppThemeStyle.TERMINAL]: faint phosphor CRT scanlines.
 */
@Composable
fun Modifier.themeScreenBackground(): Modifier {
    val spec = MaterialTheme.droidSpec
    val lineColor = when (spec.style) {
        AppThemeStyle.SKETCHY -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.16f)
        AppThemeStyle.CYBERPUNK -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.06f)
        AppThemeStyle.TERMINAL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
        else -> Color.Transparent
    }
    if (lineColor == Color.Transparent) return this

    return this.drawBehind {
        when (spec.style) {
            AppThemeStyle.SKETCHY -> {
                val step = 28.dp.toPx()
                var y = step
                while (y < size.height) {
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                    y += step
                }
            }
            AppThemeStyle.CYBERPUNK -> {
                val step = 32.dp.toPx()
                var x = step
                while (x < size.width) {
                    drawLine(
                        color = lineColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 0.75.dp.toPx(),
                    )
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.75.dp.toPx(),
                    )
                    y += step
                }
            }
            AppThemeStyle.TERMINAL -> {
                val step = 6.dp.toPx()
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                    y += step
                }
            }
            else -> Unit
        }
    }
}
