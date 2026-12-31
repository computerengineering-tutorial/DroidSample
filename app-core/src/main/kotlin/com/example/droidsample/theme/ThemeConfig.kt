package com.example.droidsample.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Available visual themes for DroidSample.
 *
 * Change [DroidThemeConfig.defaultTheme] (or call [DroidThemeConfig.setTheme] at runtime)
 * to switch the entire app's colors, typography, corner radii, borders, and elevation instantly.
 */
enum class AppThemeStyle(
    val displayName: String,
    val description: String,
    val emoji: String,
) {
    /** Classic crisp Material 3 Expressive with Indigo/Tech Blue and optional dynamic colors. */
    MATERIAL(
        displayName = "Material",
        description = "Clean Material 3 Expressive with soft rounded surfaces",
        emoji = "🎨",
    ),

    /** Hand-drawn warm notebook paper aesthetic with ink borders and serif typography. */
    SKETCHY(
        displayName = "Sketchy",
        description = "Warm parchment paper, crisp ink borders, serif headings",
        emoji = "✏️",
    ),

    /** High-contrast neon yellow, magenta, and cyan on deep obsidian void. */
    CYBERPUNK(
        displayName = "Cyberpunk",
        description = "Neon yellow & magenta accents, razor corners, tech mono",
        emoji = "⚡",
    ),

    /** Bold pop-art neo-brutalism with thick pitch-black borders and blocky shapes. */
    NEOBRUTALISM(
        displayName = "Neo-Brutalism",
        description = "Thick bold borders, punchy colors, flat blocky layout",
        emoji = "🟥",
    ),

    /** OLED phosphor-green hacker terminal with pure monospace typography. */
    TERMINAL(
        displayName = "Terminal",
        description = "Matrix green on OLED black, sharp corners, full monospace",
        emoji = "💻",
    ),

    /** Airy frost-glass arctic blue/lavender palette with generous pill-like curves. */
    GLASSMORPHIC(
        displayName = "Frost Glass",
        description = "Airy arctic blues, frosted hairlines, ultra-smooth curves",
        emoji = "🧊",
    ),

    /** Warm 80s sunset synthwave coral, amber, and plum tones. */
    SUNSET_RETRO(
        displayName = "Sunset Retro",
        description = "Warm coral, tangerine & plum dusk synthwave palette",
        emoji = "🌅",
    ),

    /** Calm Scandinavian slate, sage, and frost minimalism. */
    NORDIC_MINIMAL(
        displayName = "Nordic Minimal",
        description = "Serene slate & sage tones with whisper-thin hairlines",
        emoji = "🏔️",
    ),
}

/**
 * Geometry, border, and surface styling tokens supplied by the active [AppThemeStyle].
 */
@Immutable
data class DroidThemeSpec(
    val style: AppThemeStyle,
    val cardCorner: Dp,
    val tileCorner: Dp,
    val badgeCorner: Dp,
    val buttonCorner: Dp,
    val cardBorderWidth: Dp,
    val cardBorderAlpha: Float,
    val cardElevation: Dp,
    val useStrongBorder: Boolean = false,
)

/**
 * Complete resolved bundle for an [AppThemeStyle] in either light or dark mode.
 */
@Immutable
internal data class ResolvedAppTheme(
    val colorScheme: ColorScheme,
    val extendedColors: DroidExtendedColors,
    val typography: Typography,
    val shapes: Shapes,
    val spec: DroidThemeSpec,
)

/**
 * UI spacing density preference selectable in Theme Studio.
 */
enum class LabDensity(val displayName: String) {
    /** Generous spacing and comfortable card padding. */
    COZY("Cozy"),

    /** Tighter spacing so more diagnostics fit on screen. */
    COMPACT("Compact"),
}

/**
 * Global runtime theme configuration for DroidSample.
 *
 * ## Quick Config
 * Anyone can change the app's active theme in one line:
 * ```kotlin
 * // Change default theme here:
 * val defaultTheme = AppThemeStyle.CYBERPUNK
 *
 * // Or switch live from anywhere in code:
 * DroidThemeConfig.setTheme(AppThemeStyle.SKETCHY)
 * DroidThemeConfig.setTheme(AppThemeStyle.CYBERPUNK, context) // persists across restarts
 * ```
 */
object DroidThemeConfig {
    private const val PREFS_NAME = "droid_theme_config"
    private const val KEY_THEME = "active_theme_style"
    private const val KEY_DYNAMIC_COLOR = "use_dynamic_color"
    private const val KEY_DARK_MODE_OVERRIDE = "dark_mode_override" // null = follow system
    private const val KEY_DENSITY = "ui_density"

    /**
     * Default theme used before any persisted user override is loaded.
     * Change this value to any of the 8 [AppThemeStyle] entries:
     * `MATERIAL`, `SKETCHY`, `CYBERPUNK`, `NEOBRUTALISM`, `TERMINAL`,
     * `GLASSMORPHIC`, `SUNSET_RETRO`, `NORDIC_MINIMAL`.
     */
    val defaultTheme: AppThemeStyle = AppThemeStyle.MATERIAL

    /** Active theme observed live by [DroidSampleTheme]. */
    var currentTheme by mutableStateOf(defaultTheme)
        private set

    /** Whether Android 12+ dynamic wallpaper colors are allowed (applies to [AppThemeStyle.MATERIAL]). */
    var useDynamicColor by mutableStateOf(true)
        private set

    /** Optional forced dark/light mode (`null` follows the system setting). */
    var darkModeOverride by mutableStateOf<Boolean?>(null)
        private set

    /** Active UI spacing density observed across cards and pages. */
    var density by mutableStateOf(LabDensity.COZY)
        private set

    /** Updates the active theme live across the whole app, optionally persisting to SharedPreferences. */
    fun setTheme(theme: AppThemeStyle, context: Context? = null) {
        currentTheme = theme
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_THEME, theme.name)
            ?.apply()
    }

    /** Toggles Android 12+ dynamic wallpaper colors for [AppThemeStyle.MATERIAL]. */
    fun setDynamicColor(enabled: Boolean, context: Context? = null) {
        useDynamicColor = enabled
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(KEY_DYNAMIC_COLOR, enabled)
            ?.apply()
    }

    /** Forces light (`false`), dark (`true`), or system-default (`null`) mode. */
    fun setDarkMode(dark: Boolean?, context: Context? = null) {
        darkModeOverride = dark
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.apply {
                if (dark == null) remove(KEY_DARK_MODE_OVERRIDE) else putBoolean(KEY_DARK_MODE_OVERRIDE, dark)
            }
            ?.apply()
    }

    /** Updates the UI spacing density preference (`COZY` or `COMPACT`). */
    fun setDensity(newDensity: LabDensity, context: Context? = null) {
        density = newDensity
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_DENSITY, newDensity.name)
            ?.apply()
    }

    /** Loads any saved theme configuration from SharedPreferences (safe to call from Application/Activity). */
    fun loadSaved(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedName = prefs.getString(KEY_THEME, null)
        if (savedName != null) {
            AppThemeStyle.entries.firstOrNull { it.name == savedName }?.let {
                currentTheme = it
            }
        }
        useDynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        darkModeOverride = if (prefs.contains(KEY_DARK_MODE_OVERRIDE)) {
            prefs.getBoolean(KEY_DARK_MODE_OVERRIDE, false)
        } else {
            null
        }
        val savedDensity = prefs.getString(KEY_DENSITY, null)
        if (savedDensity != null) {
            LabDensity.entries.firstOrNull { it.name == savedDensity }?.let {
                density = it
            }
        }
    }

    /** Cycles to the next theme in [AppThemeStyle.entries] (handy for quick preview toggles). */
    fun nextTheme(context: Context? = null): AppThemeStyle {
        val entries = AppThemeStyle.entries
        val next = entries[(entries.indexOf(currentTheme) + 1) % entries.size]
        setTheme(next, context)
        return next
    }
}

/** Builds a [Typography] copy using a custom [FontFamily] across display/headline/title/body/label styles. */
private fun typographyWithFont(
    displayFont: FontFamily,
    bodyFont: FontFamily = displayFont,
): Typography = Typography.copy(
    displayLarge = Typography.displayLarge.copy(fontFamily = displayFont),
    displayMedium = Typography.displayMedium.copy(fontFamily = displayFont),
    displaySmall = Typography.displaySmall.copy(fontFamily = displayFont),
    headlineLarge = Typography.headlineLarge.copy(fontFamily = displayFont),
    headlineMedium = Typography.headlineMedium.copy(fontFamily = displayFont),
    headlineSmall = Typography.headlineSmall.copy(fontFamily = displayFont),
    titleLarge = Typography.titleLarge.copy(fontFamily = displayFont),
    titleMedium = Typography.titleMedium.copy(fontFamily = displayFont),
    titleSmall = Typography.titleSmall.copy(fontFamily = displayFont),
    bodyLarge = Typography.bodyLarge.copy(fontFamily = bodyFont),
    bodyMedium = Typography.bodyMedium.copy(fontFamily = bodyFont),
    bodySmall = Typography.bodySmall.copy(fontFamily = bodyFont),
    labelLarge = Typography.labelLarge.copy(fontFamily = bodyFont),
    labelMedium = Typography.labelMedium.copy(fontFamily = bodyFont),
    labelSmall = Typography.labelSmall.copy(fontFamily = bodyFont),
)

private fun shapesFromSpec(spec: DroidThemeSpec): Shapes = Shapes(
    extraSmall = RoundedCornerShape(spec.badgeCorner),
    small = RoundedCornerShape(spec.buttonCorner),
    medium = RoundedCornerShape(spec.cardCorner),
    large = RoundedCornerShape(spec.cardCorner + 4.dp),
    extraLarge = RoundedCornerShape(spec.cardCorner + 10.dp),
)

/** Resolves the full theme bundle for [style] and [darkTheme]. */
internal fun resolveAppTheme(
    style: AppThemeStyle,
    darkTheme: Boolean,
    materialLight: ColorScheme,
    materialDark: ColorScheme,
): ResolvedAppTheme {
    return when (style) {
        AppThemeStyle.MATERIAL -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = DroidSpacing.cardCorner,
                tileCorner = DroidSpacing.tileCorner,
                badgeCorner = DroidSpacing.badgeCorner,
                buttonCorner = 12.dp,
                cardBorderWidth = 0.75.dp,
                cardBorderAlpha = 0.45f,
                cardElevation = 1.dp,
            )
            ResolvedAppTheme(
                colorScheme = if (darkTheme) materialDark else materialLight,
                extendedColors = if (darkTheme) DarkDroidExtendedColors else LightDroidExtendedColors,
                typography = Typography,
                shapes = DroidShapes,
                spec = spec,
            )
        }

        AppThemeStyle.SKETCHY -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = 6.dp,
                tileCorner = 4.dp,
                badgeCorner = 4.dp,
                buttonCorner = 4.dp,
                cardBorderWidth = 1.5.dp,
                cardBorderAlpha = 0.85f,
                cardElevation = 0.dp,
                useStrongBorder = true,
            )
            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFD166),
                    onPrimary = Color(0xFF2B2111),
                    primaryContainer = Color(0xFF4A3B22),
                    onPrimaryContainer = Color(0xFFFFEAB5),
                    secondary = Color(0xFFFF9B85),
                    onSecondary = Color(0xFF331811),
                    secondaryContainer = Color(0xFF4D2E25),
                    onSecondaryContainer = Color(0xFFFFDCD3),
                    tertiary = Color(0xFFA8DADC),
                    onTertiary = Color(0xFF102A2C),
                    background = Color(0xFF1E1B16),
                    onBackground = Color(0xFFF3ECE0),
                    surface = Color(0xFF1E1B16),
                    onSurface = Color(0xFFF3ECE0),
                    surfaceVariant = Color(0xFF3A342B),
                    onSurfaceVariant = Color(0xFFD6CBB9),
                    surfaceContainerLowest = Color(0xFF171410),
                    surfaceContainerLow = Color(0xFF27231D),
                    surfaceContainer = Color(0xFF2F2A22),
                    surfaceContainerHigh = Color(0xFF393329),
                    surfaceContainerHighest = Color(0xFF443D32),
                    outline = Color(0xFFE6DAC6),
                    outlineVariant = Color(0xFFB3A58E),
                    error = Color(0xFFFF8A80),
                    onError = Color(0xFF3E0A06),
                    errorContainer = Color(0xFF5E221D),
                    onErrorContainer = Color(0xFFFFDAD6),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF1D4E89),
                    onPrimary = Color(0xFFFFFCF5),
                    primaryContainer = Color(0xFFFFEB99),
                    onPrimaryContainer = Color(0xFF261E00),
                    secondary = Color(0xFFC8553D),
                    onSecondary = Color(0xFFFFFCF5),
                    secondaryContainer = Color(0xFFFFDDD2),
                    onSecondaryContainer = Color(0xFF3D1308),
                    tertiary = Color(0xFF4F772D),
                    onTertiary = Color(0xFFFFFCF5),
                    background = Color(0xFFFDF8EE),
                    onBackground = Color(0xFF1F1C18),
                    surface = Color(0xFFFDF8EE),
                    onSurface = Color(0xFF1F1C18),
                    surfaceVariant = Color(0xFFEDE4D2),
                    onSurfaceVariant = Color(0xFF4C4539),
                    surfaceContainerLowest = Color(0xFFFFFDF8),
                    surfaceContainerLow = Color(0xFFF7F0E1),
                    surfaceContainer = Color(0xFFF1E8D6),
                    surfaceContainerHigh = Color(0xFFEBE0CB),
                    surfaceContainerHighest = Color(0xFFE3D6BD),
                    outline = Color(0xFF2B2620),
                    outlineVariant = Color(0xFF3A342B),
                    error = Color(0xFFB23A2E),
                    onError = Color(0xFFFFFCF5),
                    errorContainer = Color(0xFFFADAD6),
                    onErrorContainer = Color(0xFF3E0A06),
                )
            }
            val extended = if (darkTheme) {
                DarkDroidExtendedColors.copy(
                    terminalSurface = Color(0xFF14120E),
                    onTerminalSurface = Color(0xFFF3ECE0),
                )
            } else {
                LightDroidExtendedColors.copy(
                    terminalSurface = Color(0xFF26221C),
                    onTerminalSurface = Color(0xFFF7F0E1),
                )
            }
            ResolvedAppTheme(
                colorScheme = scheme,
                extendedColors = extended,
                typography = typographyWithFont(displayFont = FontFamily.Serif, bodyFont = FontFamily.Serif),
                shapes = shapesFromSpec(spec),
                spec = spec,
            )
        }

        AppThemeStyle.CYBERPUNK -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = 3.dp,
                tileCorner = 2.dp,
                badgeCorner = 2.dp,
                buttonCorner = 2.dp,
                cardBorderWidth = 1.25.dp,
                cardBorderAlpha = 0.72f,
                cardElevation = 0.dp,
                useStrongBorder = true,
            )
            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFE600),
                    onPrimary = Color(0xFF0A0A0F),
                    primaryContainer = Color(0xFF3A3400),
                    onPrimaryContainer = Color(0xFFFFF499),
                    secondary = Color(0xFFFF2A85),
                    onSecondary = Color(0xFF0A0A0F),
                    secondaryContainer = Color(0xFF4D0A29),
                    onSecondaryContainer = Color(0xFFFFB3D1),
                    tertiary = Color(0xFF00F0FF),
                    onTertiary = Color(0xFF001C1F),
                    background = Color(0xFF0A0A12),
                    onBackground = Color(0xFFF2F6FF),
                    surface = Color(0xFF0A0A12),
                    onSurface = Color(0xFFF2F6FF),
                    surfaceVariant = Color(0xFF1F1D36),
                    onSurfaceVariant = Color(0xFF9EA6C8),
                    surfaceContainerLowest = Color(0xFF05050A),
                    surfaceContainerLow = Color(0xFF121222),
                    surfaceContainer = Color(0xFF18182E),
                    surfaceContainerHigh = Color(0xFF20203B),
                    surfaceContainerHighest = Color(0xFF29294A),
                    outline = Color(0xFF00F0FF),
                    outlineVariant = Color(0xFF39D9E8),
                    error = Color(0xFFFF3864),
                    onError = Color(0xFF140005),
                    errorContainer = Color(0xFF4F091A),
                    onErrorContainer = Color(0xFFFFB8C6),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFD9006C),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFFFF04D),
                    onPrimaryContainer = Color(0xFF1A1600),
                    secondary = Color(0xFF008B99),
                    onSecondary = Color(0xFFFFFFFF),
                    secondaryContainer = Color(0xFFC2F8FF),
                    onSecondaryContainer = Color(0xFF002326),
                    tertiary = Color(0xFF5D2BFF),
                    onTertiary = Color(0xFFFFFFFF),
                    background = Color(0xFFF4F3FF),
                    onBackground = Color(0xFF0F0E1D),
                    surface = Color(0xFFF4F3FF),
                    onSurface = Color(0xFF0F0E1D),
                    surfaceVariant = Color(0xFFE0DDFF),
                    onSurfaceVariant = Color(0xFF3F3D5E),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFECEAFF),
                    surfaceContainer = Color(0xFFE4E1FA),
                    surfaceContainerHigh = Color(0xFFDAD6F5),
                    surfaceContainerHighest = Color(0xFFD0CBF0),
                    outline = Color(0xFFD9006C),
                    outlineVariant = Color(0xFF008B99),
                    error = Color(0xFFD90429),
                    onError = Color(0xFFFFFFFF),
                    errorContainer = Color(0xFFFFD6DD),
                    onErrorContainer = Color(0xFF3D000B),
                )
            }
            val extended = DarkDroidExtendedColors.copy(
                info = Color(0xFF00F0FF),
                infoContainer = if (darkTheme) Color(0xFF00363B) else Color(0xFFC2F8FF),
                onInfoContainer = if (darkTheme) Color(0xFFB3FAFF) else Color(0xFF00282B),
                warning = Color(0xFFFFE600),
                warningContainer = if (darkTheme) Color(0xFF3A3400) else Color(0xFFFFF499),
                onWarningContainer = if (darkTheme) Color(0xFFFFF499) else Color(0xFF2B2600),
                success = Color(0xFF00F59B),
                successContainer = if (darkTheme) Color(0xFF003824) else Color(0xFFC6FFEA),
                onSuccessContainer = if (darkTheme) Color(0xFFB3FFE1) else Color(0xFF002B1B),
                terminalSurface = Color(0xFF06060C),
                onTerminalSurface = Color(0xFF00F0FF),
                terminalMuted = Color(0xFF6B7BA6),
            )
            ResolvedAppTheme(
                colorScheme = scheme,
                extendedColors = extended,
                typography = typographyWithFont(displayFont = FontFamily.Monospace, bodyFont = FontFamily.SansSerif),
                shapes = shapesFromSpec(spec),
                spec = spec,
            )
        }

        AppThemeStyle.NEOBRUTALISM -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = 4.dp,
                tileCorner = 4.dp,
                badgeCorner = 4.dp,
                buttonCorner = 4.dp,
                cardBorderWidth = 2.dp,
                cardBorderAlpha = 1f,
                cardElevation = 0.dp,
                useStrongBorder = true,
            )
            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFA3E635),
                    onPrimary = Color(0xFF0A0A0A),
                    primaryContainer = Color(0xFF2D400A),
                    onPrimaryContainer = Color(0xFFE1FF9E),
                    secondary = Color(0xFFFF6B35),
                    onSecondary = Color(0xFF0A0A0A),
                    secondaryContainer = Color(0xFF4D1E0C),
                    onSecondaryContainer = Color(0xFFFFCFC0),
                    tertiary = Color(0xFF38BDF8),
                    onTertiary = Color(0xFF0A0A0A),
                    background = Color(0xFF121212),
                    onBackground = Color(0xFFFFFFFF),
                    surface = Color(0xFF121212),
                    onSurface = Color(0xFFFFFFFF),
                    surfaceVariant = Color(0xFF292929),
                    onSurfaceVariant = Color(0xFFE0E0E0),
                    surfaceContainerLowest = Color(0xFF0A0A0A),
                    surfaceContainerLow = Color(0xFF1D1D1D),
                    surfaceContainer = Color(0xFF242424),
                    surfaceContainerHigh = Color(0xFF2C2C2C),
                    surfaceContainerHighest = Color(0xFF363636),
                    outline = Color(0xFFFFFFFF),
                    outlineVariant = Color(0xFFF5F5F5),
                    error = Color(0xFFFF4D6D),
                    onError = Color(0xFF0A0A0A),
                    errorContainer = Color(0xFF4D0D1A),
                    onErrorContainer = Color(0xFFFFC9D4),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF2563EB),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFFDE047),
                    onPrimaryContainer = Color(0xFF0A0A0A),
                    secondary = Color(0xFFFF5E5B),
                    onSecondary = Color(0xFF0A0A0A),
                    secondaryContainer = Color(0xFFFFC4C3),
                    onSecondaryContainer = Color(0xFF0A0A0A),
                    tertiary = Color(0xFF22C55E),
                    onTertiary = Color(0xFF0A0A0A),
                    background = Color(0xFFFFFBEB),
                    onBackground = Color(0xFF0A0A0A),
                    surface = Color(0xFFFFFBEB),
                    onSurface = Color(0xFF0A0A0A),
                    surfaceVariant = Color(0xFFF3E8D2),
                    onSurfaceVariant = Color(0xFF1F1F1F),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFFFFFFF),
                    surfaceContainer = Color(0xFFFEF3C7),
                    surfaceContainerHigh = Color(0xFFFDE68A),
                    surfaceContainerHighest = Color(0xFFFCD34D),
                    outline = Color(0xFF0A0A0A),
                    outlineVariant = Color(0xFF0A0A0A),
                    error = Color(0xFFEF4444),
                    onError = Color(0xFFFFFFFF),
                    errorContainer = Color(0xFFFECACA),
                    onErrorContainer = Color(0xFF0A0A0A),
                )
            }
            ResolvedAppTheme(
                colorScheme = scheme,
                extendedColors = if (darkTheme) DarkDroidExtendedColors else LightDroidExtendedColors,
                typography = typographyWithFont(displayFont = FontFamily.SansSerif, bodyFont = FontFamily.SansSerif),
                shapes = shapesFromSpec(spec),
                spec = spec,
            )
        }

        AppThemeStyle.TERMINAL -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = 2.dp,
                tileCorner = 2.dp,
                badgeCorner = 2.dp,
                buttonCorner = 2.dp,
                cardBorderWidth = 1.dp,
                cardBorderAlpha = 0.65f,
                cardElevation = 0.dp,
                useStrongBorder = true,
            )
            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF39FF14),
                    onPrimary = Color(0xFF020F02),
                    primaryContainer = Color(0xFF0A2E0A),
                    onPrimaryContainer = Color(0xFFB3FFB3),
                    secondary = Color(0xFF00E5A3),
                    onSecondary = Color(0xFF002116),
                    secondaryContainer = Color(0xFF003324),
                    onSecondaryContainer = Color(0xFFA6FFE4),
                    tertiary = Color(0xFFFFB000),
                    onTertiary = Color(0xFF2B1C00),
                    background = Color(0xFF050805),
                    onBackground = Color(0xFFD0FFD0),
                    surface = Color(0xFF050805),
                    onSurface = Color(0xFFD0FFD0),
                    surfaceVariant = Color(0xFF102010),
                    onSurfaceVariant = Color(0xFF7BC77B),
                    surfaceContainerLowest = Color(0xFF020402),
                    surfaceContainerLow = Color(0xFF0A110A),
                    surfaceContainer = Color(0xFF0E170E),
                    surfaceContainerHigh = Color(0xFF132013),
                    surfaceContainerHighest = Color(0xFF182A18),
                    outline = Color(0xFF2BD92B),
                    outlineVariant = Color(0xFF1E8F1E),
                    error = Color(0xFFFF5252),
                    onError = Color(0xFF1F0000),
                    errorContainer = Color(0xFF3D0C0C),
                    onErrorContainer = Color(0xFFFFBABA),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0B6E2F),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFC8F5D4),
                    onPrimaryContainer = Color(0xFF032910),
                    secondary = Color(0xFF0E7466),
                    onSecondary = Color(0xFFFFFFFF),
                    secondaryContainer = Color(0xFFC7F0E9),
                    onSecondaryContainer = Color(0xFF042621),
                    tertiary = Color(0xFFB36B00),
                    onTertiary = Color(0xFFFFFFFF),
                    background = Color(0xFFF0F7F0),
                    onBackground = Color(0xFF0D1F0D),
                    surface = Color(0xFFF0F7F0),
                    onSurface = Color(0xFF0D1F0D),
                    surfaceVariant = Color(0xFFD8E8D8),
                    onSurfaceVariant = Color(0xFF2E542E),
                    surfaceContainerLowest = Color(0xFFFAFFFA),
                    surfaceContainerLow = Color(0xFFE6F2E6),
                    surfaceContainer = Color(0xFFDCECDC),
                    surfaceContainerHigh = Color(0xFFD2E5D2),
                    surfaceContainerHighest = Color(0xFFC7DEC7),
                    outline = Color(0xFF0B6E2F),
                    outlineVariant = Color(0xFF42915B),
                    error = Color(0xFFB91C1C),
                    onError = Color(0xFFFFFFFF),
                    errorContainer = Color(0xFFFEE2E2),
                    onErrorContainer = Color(0xFF450A0A),
                )
            }
            val extended = (if (darkTheme) DarkDroidExtendedColors else LightDroidExtendedColors).copy(
                terminalSurface = Color(0xFF020602),
                onTerminalSurface = Color(0xFF39FF14),
                terminalMuted = Color(0xFF4E8C4E),
                info = if (darkTheme) Color(0xFF00E5A3) else Color(0xFF0E7466),
                success = if (darkTheme) Color(0xFF39FF14) else Color(0xFF0B6E2F),
            )
            ResolvedAppTheme(
                colorScheme = scheme,
                extendedColors = extended,
                typography = typographyWithFont(displayFont = FontFamily.Monospace, bodyFont = FontFamily.Monospace),
                shapes = shapesFromSpec(spec),
                spec = spec,
            )
        }

        AppThemeStyle.GLASSMORPHIC -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = 24.dp,
                tileCorner = 18.dp,
                badgeCorner = 14.dp,
                buttonCorner = 16.dp,
                cardBorderWidth = 1.dp,
                cardBorderAlpha = 0.55f,
                cardElevation = 3.dp,
            )
            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF93C5FD),
                    onPrimary = Color(0xFF0C2340),
                    primaryContainer = Color(0xFF1E3A5F),
                    onPrimaryContainer = Color(0xFFDCEEFF),
                    secondary = Color(0xFFC4B5FD),
                    onSecondary = Color(0xFF23174A),
                    secondaryContainer = Color(0xFF342763),
                    onSecondaryContainer = Color(0xFFECE7FF),
                    tertiary = Color(0xFF67E8F9),
                    onTertiary = Color(0xFF082E36),
                    background = Color(0xFF0E1628),
                    onBackground = Color(0xFFEAF2FF),
                    surface = Color(0xFF0E1628),
                    onSurface = Color(0xFFEAF2FF),
                    surfaceVariant = Color(0xFF233252),
                    onSurfaceVariant = Color(0xFFB5C7E8),
                    surfaceContainerLowest = Color(0xFF0A101E),
                    surfaceContainerLow = Color(0xFF17233B),
                    surfaceContainer = Color(0xFF1D2C49),
                    surfaceContainerHigh = Color(0xFF243657),
                    surfaceContainerHighest = Color(0xFF2C4066),
                    outline = Color(0xFF6B8BC2),
                    outlineVariant = Color(0xFF476396),
                    error = Color(0xFFFDA4AF),
                    onError = Color(0xFF4C0519),
                    errorContainer = Color(0xFF6E192E),
                    onErrorContainer = Color(0xFFFFE4E6),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF2563EB),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFDBEAFE),
                    onPrimaryContainer = Color(0xFF102A5C),
                    secondary = Color(0xFF7C3AED),
                    onSecondary = Color(0xFFFFFFFF),
                    secondaryContainer = Color(0xFFEDE9FE),
                    onSecondaryContainer = Color(0xFF2E1065),
                    tertiary = Color(0xFF0891B2),
                    onTertiary = Color(0xFFFFFFFF),
                    background = Color(0xFFEFF6FF),
                    onBackground = Color(0xFF0F1E36),
                    surface = Color(0xFFEFF6FF),
                    onSurface = Color(0xFF0F1E36),
                    surfaceVariant = Color(0xFFDCE8FA),
                    onSurfaceVariant = Color(0xFF3E5270),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFF6FAFF),
                    surfaceContainer = Color(0xFFECF3FF),
                    surfaceContainerHigh = Color(0xFFE2ECFF),
                    surfaceContainerHighest = Color(0xFFD7E4FF),
                    outline = Color(0xFF93B4E8),
                    outlineVariant = Color(0xFFBBD2F5),
                    error = Color(0xFFE11D48),
                    onError = Color(0xFFFFFFFF),
                    errorContainer = Color(0xFFFFE4E6),
                    onErrorContainer = Color(0xFF4C0519),
                )
            }
            ResolvedAppTheme(
                colorScheme = scheme,
                extendedColors = if (darkTheme) DarkDroidExtendedColors else LightDroidExtendedColors,
                typography = Typography,
                shapes = shapesFromSpec(spec),
                spec = spec,
            )
        }

        AppThemeStyle.SUNSET_RETRO -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = 14.dp,
                tileCorner = 10.dp,
                badgeCorner = 8.dp,
                buttonCorner = 12.dp,
                cardBorderWidth = 1.dp,
                cardBorderAlpha = 0.5f,
                cardElevation = 2.dp,
            )
            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFF8A65),
                    onPrimary = Color(0xFF3B1306),
                    primaryContainer = Color(0xFF5C2414),
                    onPrimaryContainer = Color(0xFFFFDBD0),
                    secondary = Color(0xFFFFC15E),
                    onSecondary = Color(0xFF3B2600),
                    secondaryContainer = Color(0xFF543908),
                    onSecondaryContainer = Color(0xFFFFE8BE),
                    tertiary = Color(0xFFB388EB),
                    onTertiary = Color(0xFF281242),
                    background = Color(0xFF1A1024),
                    onBackground = Color(0xFFFCEFE9),
                    surface = Color(0xFF1A1024),
                    onSurface = Color(0xFFFCEFE9),
                    surfaceVariant = Color(0xFF352142),
                    onSurfaceVariant = Color(0xFFD9C0CF),
                    surfaceContainerLowest = Color(0xFF120A19),
                    surfaceContainerLow = Color(0xFF231630),
                    surfaceContainer = Color(0xFF2B1C3A),
                    surfaceContainerHigh = Color(0xFF362447),
                    surfaceContainerHighest = Color(0xFF412D54),
                    outline = Color(0xFFB589A6),
                    outlineVariant = Color(0xFF6B4768),
                    error = Color(0xFFFF6E7F),
                    onError = Color(0xFF450010),
                    errorContainer = Color(0xFF661224),
                    onErrorContainer = Color(0xFFFFD6DC),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFD94F30),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFFFDBCF),
                    onPrimaryContainer = Color(0xFF3B0D00),
                    secondary = Color(0xFFC97B00),
                    onSecondary = Color(0xFFFFFFFF),
                    secondaryContainer = Color(0xFFFFE9BD),
                    onSecondaryContainer = Color(0xFF382000),
                    tertiary = Color(0xFF7B4CA0),
                    onTertiary = Color(0xFFFFFFFF),
                    background = Color(0xFFFFF5EE),
                    onBackground = Color(0xFF2A1822),
                    surface = Color(0xFFFFF5EE),
                    onSurface = Color(0xFF2A1822),
                    surfaceVariant = Color(0xFFF5DFD3),
                    onSurfaceVariant = Color(0xFF5D404A),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFFFEDE2),
                    surfaceContainer = Color(0xFFFCE4D6),
                    surfaceContainerHigh = Color(0xFFF5D8C9),
                    surfaceContainerHighest = Color(0xFFEDD0C0),
                    outline = Color(0xFFAC7E78),
                    outlineVariant = Color(0xFFDFC0B6),
                    error = Color(0xFFC62843),
                    onError = Color(0xFFFFFFFF),
                    errorContainer = Color(0xFFFFD9DE),
                    onErrorContainer = Color(0xFF40000D),
                )
            }
            ResolvedAppTheme(
                colorScheme = scheme,
                extendedColors = if (darkTheme) DarkDroidExtendedColors else LightDroidExtendedColors,
                typography = Typography,
                shapes = shapesFromSpec(spec),
                spec = spec,
            )
        }

        AppThemeStyle.NORDIC_MINIMAL -> {
            val spec = DroidThemeSpec(
                style = style,
                cardCorner = 10.dp,
                tileCorner = 8.dp,
                badgeCorner = 6.dp,
                buttonCorner = 8.dp,
                cardBorderWidth = 0.5.dp,
                cardBorderAlpha = 0.5f,
                cardElevation = 0.dp,
            )
            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF88C0D0),
                    onPrimary = Color(0xFF152930),
                    primaryContainer = Color(0xFF2D434D),
                    onPrimaryContainer = Color(0xFFD8ECF2),
                    secondary = Color(0xFFA3BE8C),
                    onSecondary = Color(0xFF1E2B14),
                    secondaryContainer = Color(0xFF334229),
                    onSecondaryContainer = Color(0xFFDCEAD0),
                    tertiary = Color(0xFFB48EAD),
                    onTertiary = Color(0xFF2E1E2B),
                    background = Color(0xFF2E3440),
                    onBackground = Color(0xFFECEFF4),
                    surface = Color(0xFF2E3440),
                    onSurface = Color(0xFFECEFF4),
                    surfaceVariant = Color(0xFF434C5E),
                    onSurfaceVariant = Color(0xFFD8DEE9),
                    surfaceContainerLowest = Color(0xFF242933),
                    surfaceContainerLow = Color(0xFF353C4A),
                    surfaceContainer = Color(0xFF3B4252),
                    surfaceContainerHigh = Color(0xFF434C5E),
                    surfaceContainerHighest = Color(0xFF4C566A),
                    outline = Color(0xFF6B778E),
                    outlineVariant = Color(0xFF4C566A),
                    error = Color(0xFFBF616A),
                    onError = Color(0xFF2E0D11),
                    errorContainer = Color(0xFF4E2328),
                    onErrorContainer = Color(0xFFF5D0D4),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF3B5F73),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFDCE8EE),
                    onPrimaryContainer = Color(0xFF162A36),
                    secondary = Color(0xFF55705A),
                    onSecondary = Color(0xFFFFFFFF),
                    secondaryContainer = Color(0xFFDDE8DF),
                    onSecondaryContainer = Color(0xFF1C291F),
                    tertiary = Color(0xFF7D6178),
                    onTertiary = Color(0xFFFFFFFF),
                    background = Color(0xFFF5F7FA),
                    onBackground = Color(0xFF2E3440),
                    surface = Color(0xFFF5F7FA),
                    onSurface = Color(0xFF2E3440),
                    surfaceVariant = Color(0xFFE5E9F0),
                    onSurfaceVariant = Color(0xFF4C566A),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFECEFF4),
                    surfaceContainer = Color(0xFFE5E9F0),
                    surfaceContainerHigh = Color(0xFFDDE3EC),
                    surfaceContainerHighest = Color(0xFFD5DCE6),
                    outline = Color(0xFF8C96A8),
                    outlineVariant = Color(0xFFC8D0DC),
                    error = Color(0xFFA84A52),
                    onError = Color(0xFFFFFFFF),
                    errorContainer = Color(0xFFF4D9DC),
                    onErrorContainer = Color(0xFF381216),
                )
            }
            ResolvedAppTheme(
                colorScheme = scheme,
                extendedColors = if (darkTheme) DarkDroidExtendedColors else LightDroidExtendedColors,
                typography = Typography,
                shapes = shapesFromSpec(spec),
                spec = spec,
            )
        }
    }
}
