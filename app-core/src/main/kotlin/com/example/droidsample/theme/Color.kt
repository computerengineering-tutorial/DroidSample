package com.example.droidsample.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Primary Indigo / Tech Blue Palette
val PrimaryLight = Color(0xFF0061A4)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFD1E4FF)
val OnPrimaryContainerLight = Color(0xFF001D36)

val PrimaryDark = Color(0xFF9ECAFF)
val OnPrimaryDark = Color(0xFF003258)
val PrimaryContainerDark = Color(0xFF00497D)
val OnPrimaryContainerDark = Color(0xFFD1E4FF)

// Secondary Slate / Teal
val SecondaryLight = Color(0xFF535F70)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFD7E3F7)
val OnSecondaryContainerLight = Color(0xFF101C2B)

val SecondaryDark = Color(0xFFBBC7DB)
val OnSecondaryDark = Color(0xFF253140)
val SecondaryContainerDark = Color(0xFF3B4858)
val OnSecondaryContainerDark = Color(0xFFD7E3F7)

// Tertiary Violet / Plum
val TertiaryLight = Color(0xFF6B5778)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFF2DAFF)
val OnTertiaryContainerLight = Color(0xFF251431)

val TertiaryDark = Color(0xFFD7BEE4)
val OnTertiaryDark = Color(0xFF3B2948)
val TertiaryContainerDark = Color(0xFF523F5F)
val OnTertiaryContainerDark = Color(0xFFF2DAFF)

// Background & Surface Hierarchy (Light)
val BackgroundLight = Color(0xFFF8FAFE)
val OnBackgroundLight = Color(0xFF191C20)
val SurfaceLight = Color(0xFFF8FAFE)
val OnSurfaceLight = Color(0xFF191C20)
val SurfaceVariantLight = Color(0xFFDFE2EB)
val OnSurfaceVariantLight = Color(0xFF43474E)
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF2F4F9)
val SurfaceContainerLight = Color(0xFFECEEF4)
val SurfaceContainerHighLight = Color(0xFFE6E8EE)
val SurfaceContainerHighestLight = Color(0xFFE0E2E8)

// Background & Surface Hierarchy (Dark)
val BackgroundDark = Color(0xFF111318)
val OnBackgroundDark = Color(0xFFE2E2E9)
val SurfaceDark = Color(0xFF111318)
val OnSurfaceDark = Color(0xFFE2E2E9)
val SurfaceVariantDark = Color(0xFF43474E)
val OnSurfaceVariantDark = Color(0xFFC3C7CF)
val SurfaceContainerLowestDark = Color(0xFF0C0E13)
val SurfaceContainerLowDark = Color(0xFF191C20)
val SurfaceContainerDark = Color(0xFF1D2024)
val SurfaceContainerHighDark = Color(0xFF282A2F)
val SurfaceContainerHighestDark = Color(0xFF33353A)

// Outline & Error
val OutlineLight = Color(0xFF73777F)
val OutlineVariantLight = Color(0xFFC3C7CF)
val OutlineDark = Color(0xFF8D9199)
val OutlineVariantDark = Color(0xFF43474E)
val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)
val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)

// Legacy compatibility aliases
val Purple80 = PrimaryDark
val PurpleGrey80 = SecondaryDark
val Pink80 = TertiaryDark
val Purple40 = PrimaryLight
val PurpleGrey40 = SecondaryLight
val Pink40 = TertiaryLight

/**
 * Semantic status, terminal, overlay, and telemetry chart color tokens beyond Material 3 defaults.
 */
@Immutable
data class DroidExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val terminalSurface: Color,
    val onTerminalSurface: Color,
    val terminalMuted: Color,
    val overlaySurface: Color,
    val onOverlaySurface: Color,
    val chartPalette: List<Color>,
)

/** Light-mode semantic color palette for DroidSample telemetry and status badges. */
val LightDroidExtendedColors = DroidExtendedColors(
    success = Color(0xFF1E7E34),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD7F5DD),
    onSuccessContainer = Color(0xFF0A3615),
    warning = Color(0xFFB85C00),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFE6C7),
    onWarningContainer = Color(0xFF3D1D00),
    info = Color(0xFF026AA7),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFD5EEFF),
    onInfoContainer = Color(0xFF002642),
    terminalSurface = Color(0xFF141820),
    onTerminalSurface = Color(0xFFE1E8F0),
    terminalMuted = Color(0xFF8C9BAE),
    overlaySurface = Color(0xB30D1117),
    onOverlaySurface = Color(0xFFF5F7FA),
    chartPalette = listOf(
        Color(0xFF0061A4),
        Color(0xFF1E7E34),
        Color(0xFFD95F02),
        Color(0xFF7B4EA3),
        Color(0xFF00838F),
        Color(0xFFC62828),
    ),
)

/** Dark-mode semantic color palette for DroidSample telemetry and status badges. */
val DarkDroidExtendedColors = DroidExtendedColors(
    success = Color(0xFF7BDF91),
    onSuccess = Color(0xFF003917),
    successContainer = Color(0xFF145227),
    onSuccessContainer = Color(0xFFBEF7C9),
    warning = Color(0xFFFFB86C),
    onWarning = Color(0xFF4A2500),
    warningContainer = Color(0xFF6B3A00),
    onWarningContainer = Color(0xFFFFE0BF),
    info = Color(0xFF7FD0FF),
    onInfo = Color(0xFF00344F),
    infoContainer = Color(0xFF004C70),
    onInfoContainer = Color(0xFFC9EBFF),
    terminalSurface = Color(0xFF0B0E14),
    onTerminalSurface = Color(0xFFDCE4EE),
    terminalMuted = Color(0xFF7E8D9E),
    overlaySurface = Color(0xB3090C10),
    onOverlaySurface = Color(0xFFF2F5F8),
    chartPalette = listOf(
        Color(0xFF7FD0FF),
        Color(0xFF7BDF91),
        Color(0xFFFFB86C),
        Color(0xFFD7BEE4),
        Color(0xFF4DD0E1),
        Color(0xFFFF8A80),
    ),
)
