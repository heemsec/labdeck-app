package dev.heems.labdeck.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Material 3 Fidelity colors from seed #6D5CDE, locked in docs/DESIGN.md.
 * Screens use [MaterialTheme] roles. Do not copy these hex values into UI code.
 */
object LabDeckColors {
    val darkPrimary = Color(0xFFC7BFFF)
    val darkOnPrimary = Color(0xFF2B029D)
    val darkPrimaryContainer = Color(0xFF6D5CDE)
    val darkOnPrimaryContainer = Color(0xFFF8F3FF)
    val darkSecondary = Color(0xFFC7C0FA)
    val darkOnSecondary = Color(0xFF302A59)
    val darkSecondaryContainer = Color(0xFF494374)
    val darkOnSecondaryContainer = Color(0xFFB9B2EB)
    val darkTertiary = Color(0xFFFFB873)
    val darkOnTertiary = Color(0xFF4A2800)
    val darkTertiaryContainer = Color(0xFFA55F00)
    val darkOnTertiaryContainer = Color(0xFFFFF3EB)
    val darkError = Color(0xFFFFB4AB)
    val darkOnError = Color(0xFF690005)
    val darkErrorContainer = Color(0xFF93000A)
    val darkOnErrorContainer = Color(0xFFFFDAD6)
    val darkBackground = Color(0xFF14121A)
    val darkOnBackground = Color(0xFFE5E0EC)
    val darkSurfaceDim = Color(0xFF14121A)
    val darkSurfaceBright = Color(0xFF3A3841)
    val darkSurfaceContainerLowest = Color(0xFF0E0D15)
    val darkSurfaceContainerLow = Color(0xFF1C1B23)
    val darkSurfaceContainer = Color(0xFF201F27)
    val darkSurfaceContainerHigh = Color(0xFF2A2931)
    val darkSurfaceContainerHighest = Color(0xFF35343C)
    val darkSurfaceVariant = Color(0xFF474554)
    val darkOnSurfaceVariant = Color(0xFFC9C4D6)
    val darkOutline = Color(0xFF928E9F)
    val darkOutlineVariant = Color(0xFF474554)
    val darkInverseSurface = Color(0xFFE5E0EC)
    val darkInverseOnSurface = Color(0xFF312F38)
    val darkInversePrimary = Color(0xFF5B49CB)

    val lightPrimary = Color(0xFF5441C4)
    val lightOnPrimary = Color(0xFFFFFFFF)
    val lightPrimaryContainer = Color(0xFF6D5CDE)
    val lightOnPrimaryContainer = Color(0xFFF8F3FF)
    val lightSecondary = Color(0xFF5E588B)
    val lightOnSecondary = Color(0xFFFFFFFF)
    val lightSecondaryContainer = Color(0xFFCDC5FF)
    val lightOnSecondaryContainer = Color(0xFF565082)
    val lightTertiary = Color(0xFF824A00)
    val lightOnTertiary = Color(0xFFFFFFFF)
    val lightTertiaryContainer = Color(0xFFA55F00)
    val lightOnTertiaryContainer = Color(0xFFFFF3EB)
    val lightError = Color(0xFFBA1A1A)
    val lightOnError = Color(0xFFFFFFFF)
    val lightErrorContainer = Color(0xFFFFDAD6)
    val lightOnErrorContainer = Color(0xFF93000A)
    val lightBackground = Color(0xFFFCF8FF)
    val lightOnBackground = Color(0xFF1C1B23)
    val lightSurfaceDim = Color(0xFFDDD8E3)
    val lightSurfaceBright = Color(0xFFFCF8FF)
    val lightSurfaceContainerLowest = Color(0xFFFFFFFF)
    val lightSurfaceContainerLow = Color(0xFFF6F2FD)
    val lightSurfaceContainer = Color(0xFFF1ECF7)
    val lightSurfaceContainerHigh = Color(0xFFEBE6F2)
    val lightSurfaceContainerHighest = Color(0xFFE5E0EC)
    val lightSurfaceVariant = Color(0xFFE5E0F2)
    val lightOnSurfaceVariant = Color(0xFF474554)
    val lightOutline = Color(0xFF787585)
    val lightOutlineVariant = Color(0xFFC9C4D6)
    val lightInverseSurface = Color(0xFF312F38)
    val lightInverseOnSurface = Color(0xFFF4EFFA)
    val lightInversePrimary = Color(0xFFC7BFFF)
    val lightSurfaceTint = Color(0xFF5B49CB)

    val scrim = Color(0x80000000)
}

data class LabDeckStatusColors(
    val upForeground: Color,
    val upBackground: Color,
    val slowForeground: Color,
    val slowBackground: Color,
    val downForeground: Color,
    val downBackground: Color,
    val unknownForeground: Color,
    val unknownBackground: Color,
)

/**
 * Status colors are fixed. Material You must not replace them.
 * Away uses the unknown pair.
 */
object LabDeckStatus {
    val dark = LabDeckStatusColors(
        upForeground = Color(0xFFC2EEB9),
        upBackground = Color(0xFF183C17),
        slowForeground = Color(0xFFF3BE62),
        slowBackground = Color(0xFF322000),
        downForeground = Color(0xFFFFDAD6),
        downBackground = Color(0xFF93000A),
        unknownForeground = Color(0xFFC9C5D0),
        unknownBackground = Color(0xFF2C2B33),
    )
    val light = LabDeckStatusColors(
        upForeground = Color(0xFF1B5E1B),
        upBackground = Color(0xFFC2EEB9),
        slowForeground = Color(0xFF633F00),
        slowBackground = Color(0xFFFFDEAB),
        downForeground = Color(0xFF93000A),
        downBackground = Color(0xFFFFDAD6),
        unknownForeground = Color(0xFF474554),
        unknownBackground = Color(0xFFE5E1EC),
    )
}

internal fun labDeckDarkColorScheme() = darkColorScheme(
    primary = LabDeckColors.darkPrimary,
    onPrimary = LabDeckColors.darkOnPrimary,
    primaryContainer = LabDeckColors.darkPrimaryContainer,
    onPrimaryContainer = LabDeckColors.darkOnPrimaryContainer,
    inversePrimary = LabDeckColors.darkInversePrimary,
    secondary = LabDeckColors.darkSecondary,
    onSecondary = LabDeckColors.darkOnSecondary,
    secondaryContainer = LabDeckColors.darkSecondaryContainer,
    onSecondaryContainer = LabDeckColors.darkOnSecondaryContainer,
    tertiary = LabDeckColors.darkTertiary,
    onTertiary = LabDeckColors.darkOnTertiary,
    tertiaryContainer = LabDeckColors.darkTertiaryContainer,
    onTertiaryContainer = LabDeckColors.darkOnTertiaryContainer,
    error = LabDeckColors.darkError,
    onError = LabDeckColors.darkOnError,
    errorContainer = LabDeckColors.darkErrorContainer,
    onErrorContainer = LabDeckColors.darkOnErrorContainer,
    background = LabDeckColors.darkBackground,
    onBackground = LabDeckColors.darkOnBackground,
    surface = LabDeckColors.darkBackground,
    onSurface = LabDeckColors.darkOnBackground,
    surfaceVariant = LabDeckColors.darkSurfaceVariant,
    onSurfaceVariant = LabDeckColors.darkOnSurfaceVariant,
    surfaceTint = LabDeckColors.darkPrimary,
    inverseSurface = LabDeckColors.darkInverseSurface,
    inverseOnSurface = LabDeckColors.darkInverseOnSurface,
    outline = LabDeckColors.darkOutline,
    outlineVariant = LabDeckColors.darkOutlineVariant,
    scrim = LabDeckColors.scrim,
    surfaceBright = LabDeckColors.darkSurfaceBright,
    surfaceDim = LabDeckColors.darkSurfaceDim,
    surfaceContainerLowest = LabDeckColors.darkSurfaceContainerLowest,
    surfaceContainerLow = LabDeckColors.darkSurfaceContainerLow,
    surfaceContainer = LabDeckColors.darkSurfaceContainer,
    surfaceContainerHigh = LabDeckColors.darkSurfaceContainerHigh,
    surfaceContainerHighest = LabDeckColors.darkSurfaceContainerHighest,
)

internal fun labDeckLightColorScheme() = lightColorScheme(
    primary = LabDeckColors.lightPrimary,
    onPrimary = LabDeckColors.lightOnPrimary,
    primaryContainer = LabDeckColors.lightPrimaryContainer,
    onPrimaryContainer = LabDeckColors.lightOnPrimaryContainer,
    inversePrimary = LabDeckColors.lightInversePrimary,
    secondary = LabDeckColors.lightSecondary,
    onSecondary = LabDeckColors.lightOnSecondary,
    secondaryContainer = LabDeckColors.lightSecondaryContainer,
    onSecondaryContainer = LabDeckColors.lightOnSecondaryContainer,
    tertiary = LabDeckColors.lightTertiary,
    onTertiary = LabDeckColors.lightOnTertiary,
    tertiaryContainer = LabDeckColors.lightTertiaryContainer,
    onTertiaryContainer = LabDeckColors.lightOnTertiaryContainer,
    error = LabDeckColors.lightError,
    onError = LabDeckColors.lightOnError,
    errorContainer = LabDeckColors.lightErrorContainer,
    onErrorContainer = LabDeckColors.lightOnErrorContainer,
    background = LabDeckColors.lightBackground,
    onBackground = LabDeckColors.lightOnBackground,
    surface = LabDeckColors.lightBackground,
    onSurface = LabDeckColors.lightOnBackground,
    surfaceVariant = LabDeckColors.lightSurfaceVariant,
    onSurfaceVariant = LabDeckColors.lightOnSurfaceVariant,
    surfaceTint = LabDeckColors.lightSurfaceTint,
    inverseSurface = LabDeckColors.lightInverseSurface,
    inverseOnSurface = LabDeckColors.lightInverseOnSurface,
    outline = LabDeckColors.lightOutline,
    outlineVariant = LabDeckColors.lightOutlineVariant,
    scrim = LabDeckColors.scrim,
    surfaceBright = LabDeckColors.lightSurfaceBright,
    surfaceDim = LabDeckColors.lightSurfaceDim,
    surfaceContainerLowest = LabDeckColors.lightSurfaceContainerLowest,
    surfaceContainerLow = LabDeckColors.lightSurfaceContainerLow,
    surfaceContainer = LabDeckColors.lightSurfaceContainer,
    surfaceContainerHigh = LabDeckColors.lightSurfaceContainerHigh,
    surfaceContainerHighest = LabDeckColors.lightSurfaceContainerHighest,
)
