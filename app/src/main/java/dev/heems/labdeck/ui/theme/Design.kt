package dev.heems.labdeck.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class LabDeckSpacing(
    val space0: Dp = 0.dp,
    val space1: Dp = 4.dp,
    val space2: Dp = 8.dp,
    val space3: Dp = 12.dp,
    val space4: Dp = 16.dp,
    val space5: Dp = 20.dp,
    val space6: Dp = 24.dp,
    val space8: Dp = 32.dp,
    val space10: Dp = 40.dp,
    val space12: Dp = 48.dp,
    val screenHorizontal: Dp = 16.dp,
    val detailPaneInset: Dp = 24.dp,
    val readingMeasure: Dp = 420.dp,
    val emptyIcon: Dp = 48.dp,
    val emptyGlyph: Dp = 24.dp,
)

internal val LabDeckShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Setting-section cards and the future health header. Not a Material slot. */
internal val LabDeckLargeIncreased = RoundedCornerShape(20.dp)

private val LocalLabDeckSpacing = staticCompositionLocalOf { LabDeckSpacing() }
private val LocalLabDeckStatusColors = staticCompositionLocalOf { LabDeckStatus.dark }

internal val LocalLabDeckSpacingProvider = LocalLabDeckSpacing
internal val LocalLabDeckStatusColorsProvider = LocalLabDeckStatusColors

object LabDeckDesign {
    val spacing: LabDeckSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalLabDeckSpacing.current

    val status: LabDeckStatusColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLabDeckStatusColors.current
}
