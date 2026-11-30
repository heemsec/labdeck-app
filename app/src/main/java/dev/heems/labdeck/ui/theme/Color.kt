package dev.heems.labdeck.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Graphite palette from docs/DESIGN.md. Surfaces stay neutral grey.
 * Screens use [MaterialTheme] roles. Do not copy these hex values into UI code.
 */
object LabDeckColors {
    val transparentTint = Color.Transparent

    val darkPrimary = Color(0xFFA99BFA)
    val darkOnPrimary = Color(0xFF111018)
    val darkPrimaryContainer = Color(0xFF8270F2)
    val darkOnPrimaryContainer = Color(0xFF111018)
    val darkSecondary = Color(0xFF7FB2F5)
    val darkOnSecondary = Color(0xFF111018)
    val darkSecondaryContainer = Color(0xFF1A2C44)
    val darkOnSecondaryContainer = Color(0xFFEDEDEF)
    val darkTertiary = Color(0xFF8FD3C1)
    val darkOnTertiary = Color(0xFF111018)
    val darkTertiaryContainer = Color(0xFF1A3330)
    val darkOnTertiaryContainer = Color(0xFF8FD3C1)
    val darkError = Color(0xFFF48C84)
    val darkOnError = Color(0xFF111018)
    val darkErrorContainer = Color(0xFF3B1C1A)
    val darkOnErrorContainer = Color(0xFFF48C84)
    val darkBackground = Color(0xFF0F1012)
    val darkOnBackground = Color(0xFFEDEDEF)
    val darkSurfaceDim = Color(0xFF0F1012)
    val darkSurfaceBright = Color(0xFF3A3B42)
    val darkSurfaceContainerLowest = Color(0xFF141518)
    val darkSurfaceContainerLow = Color(0xFF16171A)
    val darkSurfaceContainer = Color(0xFF18191C)
    val darkSurfaceContainerHigh = Color(0xFF212226)
    val darkSurfaceContainerHighest = Color(0xFF2A2B30)
    val darkSurfaceVariant = Color(0xFF2A2B30)
    val darkOnSurfaceVariant = Color(0xFFA3A4AB)
    val darkOutline = Color(0xFF3A3B42)
    val darkOutlineVariant = Color(0xFF2A2B30)
    val darkInverseSurface = Color(0xFFF6F6F7)
    val darkInverseOnSurface = Color(0xFF16171A)
    val darkInversePrimary = Color(0xFF5A43DB)

    val lightPrimary = Color(0xFF5A43DB)
    val lightOnPrimary = Color(0xFFFFFFFF)
    val lightPrimaryContainer = Color(0xFF4330C0)
    val lightOnPrimaryContainer = Color(0xFFFFFFFF)
    val lightSecondary = Color(0xFF1B56AD)
    val lightOnSecondary = Color(0xFFFFFFFF)
    val lightSecondaryContainer = Color(0xFFE7F0FB)
    val lightOnSecondaryContainer = Color(0xFF1B56AD)
    val lightTertiary = Color(0xFF0F6E5A)
    val lightOnTertiary = Color(0xFFFFFFFF)
    val lightTertiaryContainer = Color(0xFFE4F6F1)
    val lightOnTertiaryContainer = Color(0xFF0F6E5A)
    val lightError = Color(0xFFB3261E)
    val lightOnError = Color(0xFFFFFFFF)
    val lightErrorContainer = Color(0xFFFDECEA)
    val lightOnErrorContainer = Color(0xFFB3261E)
    val lightSurface = Color(0xFFFBFBFC)
    val lightBackground = Color(0xFFF6F6F7)
    val lightOnBackground = Color(0xFF16171A)
    val lightSurfaceDim = Color(0xFFE3E3E8)
    val lightSurfaceBright = Color(0xFFFFFFFF)
    val lightSurfaceContainerLowest = Color(0xFFFFFFFF)
    val lightSurfaceContainerLow = Color(0xFFFBFBFC)
    val lightSurfaceContainer = Color(0xFFFFFFFF)
    val lightSurfaceContainerHigh = Color(0xFFEEEDF7)
    val lightSurfaceContainerHighest = Color(0xFFE3E3E8)
    val lightSurfaceVariant = Color(0xFFE3E3E8)
    val lightOnSurfaceVariant = Color(0xFF565760)
    val lightOutline = Color(0xFFD1D1D8)
    val lightOutlineVariant = Color(0xFFE3E3E8)
    val lightInverseSurface = Color(0xFF141518)
    val lightInverseOnSurface = Color(0xFFEDEDEF)
    val lightInversePrimary = Color(0xFFA99BFA)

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
 * Away uses the unknown pair. Words, icons, and chip shapes stay paired with these.
 */
object LabDeckStatus {
    val dark = LabDeckStatusColors(
        upForeground = Color(0xFF8FD3C1),
        upBackground = Color(0xFF1A3330),
        slowForeground = Color(0xFFE8B86A),
        slowBackground = Color(0xFF3A2A10),
        downForeground = Color(0xFFF48C84),
        downBackground = Color(0xFF3B1C1A),
        unknownForeground = Color(0xFFA3A4AB),
        unknownBackground = Color(0xFF212226),
    )
    val light = LabDeckStatusColors(
        upForeground = Color(0xFF0F6E5A),
        upBackground = Color(0xFFE4F6F1),
        slowForeground = Color(0xFF8A4B00),
        slowBackground = Color(0xFFFFF1DE),
        downForeground = Color(0xFFB3261E),
        downBackground = Color(0xFFFDECEA),
        unknownForeground = Color(0xFF565760),
        unknownBackground = Color(0xFFEEEDF7),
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
    surface = LabDeckColors.darkSurfaceContainerLowest,
    onSurface = LabDeckColors.darkOnBackground,
    surfaceVariant = LabDeckColors.darkSurfaceVariant,
    onSurfaceVariant = LabDeckColors.darkOnSurfaceVariant,
    surfaceTint = LabDeckColors.transparentTint,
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
    surface = LabDeckColors.lightSurface,
    onSurface = LabDeckColors.lightOnBackground,
    surfaceVariant = LabDeckColors.lightSurfaceVariant,
    onSurfaceVariant = LabDeckColors.lightOnSurfaceVariant,
    surfaceTint = LabDeckColors.transparentTint,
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
