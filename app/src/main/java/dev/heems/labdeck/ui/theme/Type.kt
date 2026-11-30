package dev.heems.labdeck.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.heems.labdeck.R

/**
 * Manrope is bundled as the official variable font (weights 400–700).
 * IBM Plex Mono is the official Regular and Medium cuts. Neither file is
 * modified, and neither is downloaded at runtime. Licenses:
 * assets/licenses/manrope-OFL.txt and assets/licenses/ibm-plex-mono-OFL.txt.
 */
private fun manrope(weight: Int) = Font(
    resId = R.font.manrope,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

internal val ManropeFamily = FontFamily(
    manrope(400),
    manrope(500),
    manrope(600),
    manrope(700),
)

internal val IbmPlexMonoFamily = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
)

private fun ui(
    weight: FontWeight,
    size: Int,
    line: Int,
    tracking: Float,
) = TextStyle(
    fontFamily = ManropeFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

private fun data(
    weight: FontWeight,
    size: Int,
    line: Int,
) = TextStyle(
    fontFamily = IbmPlexMonoFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = "tnum, zero",
)

internal val LabDeckTypography = Typography(
    displayLarge = ui(FontWeight.Normal, 57, 64, -0.25f),
    displayMedium = ui(FontWeight.Normal, 45, 52, 0f),
    displaySmall = ui(FontWeight.Bold, 36, 44, 0f),
    headlineLarge = ui(FontWeight.Normal, 32, 40, 0f),
    headlineMedium = ui(FontWeight.Normal, 28, 36, 0f),
    headlineSmall = ui(FontWeight.SemiBold, 24, 32, 0f),
    titleLarge = ui(FontWeight.SemiBold, 22, 28, 0f),
    titleMedium = ui(FontWeight.SemiBold, 16, 24, 0.15f),
    titleSmall = ui(FontWeight.Medium, 14, 20, 0.1f),
    bodyLarge = ui(FontWeight.Normal, 16, 24, 0.5f),
    bodyMedium = ui(FontWeight.Normal, 14, 20, 0.25f),
    bodySmall = ui(FontWeight.Normal, 12, 16, 0.4f),
    labelLarge = ui(FontWeight.Medium, 14, 20, 0.1f),
    labelMedium = ui(FontWeight.Medium, 12, 16, 0.5f),
    labelSmall = ui(FontWeight.Medium, 11, 16, 0.5f),
)

internal object LabDeckType {
    val dataLarge = data(FontWeight.Medium, 22, 28)
    val dataMedium = data(FontWeight.Normal, 13, 18)
    val dataSmall = data(FontWeight.Normal, 11, 16)
}
