package com.example.droidsample.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

/** Unified Material 3 shape scale for cards, banners, pills, and dialogs. */
val DroidShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Default geometry and border specification for [AppThemeStyle.MATERIAL]. */
private val DefaultDroidThemeSpec = DroidThemeSpec(
    style = AppThemeStyle.MATERIAL,
    cardCorner = DroidSpacing.cardCorner,
    tileCorner = DroidSpacing.tileCorner,
    badgeCorner = DroidSpacing.badgeCorner,
    buttonCorner = 12.dp,
    cardBorderWidth = 0.75.dp,
    cardBorderAlpha = 0.45f,
    cardElevation = 1.dp,
)

/** CompositionLocal providing [DroidExtendedColors] for the active light or dark theme. */
val LocalDroidColors = staticCompositionLocalOf { LightDroidExtendedColors }

/** CompositionLocal providing [DroidThemeSpec] (corners, border widths, elevation) for the active theme. */
val LocalDroidThemeSpec = staticCompositionLocalOf { DefaultDroidThemeSpec }

/**
 * Convenience accessor for DroidSample semantic telemetry and status colors via [MaterialTheme].
 */
val MaterialTheme.droidColors: DroidExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalDroidColors.current

/**
 * Convenience accessor for active theme geometry, border, and elevation tokens via [MaterialTheme].
 */
val MaterialTheme.droidSpec: DroidThemeSpec
    @Composable
    @ReadOnlyComposable
    get() = LocalDroidThemeSpec.current

/**
 * Theme wrapper driven live by [DroidThemeConfig].
 * Supports all 8 [AppThemeStyle] themes, light/dark modes, and Android 12+ dynamic colors
 * (when [style] is [AppThemeStyle.MATERIAL]).
 */
@Composable
fun DroidSampleTheme(
    darkTheme: Boolean = DroidThemeConfig.darkModeOverride ?: isSystemInDarkTheme(),
    dynamicColor: Boolean = DroidThemeConfig.useDynamicColor,
    style: AppThemeStyle = DroidThemeConfig.currentTheme,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val materialLight = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicLightColorScheme(context)
    } else {
        LightColorScheme
    }
    val materialDark = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        DarkColorScheme
    }

    val resolved = resolveAppTheme(
        style = style,
        darkTheme = darkTheme,
        materialLight = materialLight,
        materialDark = materialDark,
    )

    CompositionLocalProvider(
        LocalDroidColors provides resolved.extendedColors,
        LocalDroidThemeSpec provides resolved.spec,
    ) {
        MaterialTheme(
            colorScheme = resolved.colorScheme,
            typography = resolved.typography,
            shapes = resolved.shapes,
            content = content,
        )
    }
}
