package dev.heems.labdeck.ui.panes

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.min

const val TWO_PANE_MIN_WIDTH_DP = 800.0
const val TWO_PANE_MIN_HEIGHT_DP = 480.0

data class PaneChoice(
    val twoPane: Boolean,
    val nav: String,
    val listDp: Double,
    val detailDp: Double,
    val spacerDp: Int,
)

/** Two panes only at width >= 800dp, height >= 480dp, and not tabletop. */
fun labDeckPane(widthDp: Double, heightDp: Double, tabletop: Boolean): PaneChoice {
    val bar = widthDp < 600.0 || heightDp < TWO_PANE_MIN_HEIGHT_DP || tabletop
    val rail = if (bar) 0.0 else 80.0
    val two = widthDp >= TWO_PANE_MIN_WIDTH_DP && heightDp >= TWO_PANE_MIN_HEIGHT_DP && !tabletop
    return if (two) {
        val list = min(400.0, floor(widthDp * 0.42 + 0.5))
        PaneChoice(true, "RAIL", list, round1(widthDp - rail - 24.0 - list), 24)
    } else {
        PaneChoice(false, if (bar) "BAR" else "RAIL", round1(widthDp - rail), 0.0, 0)
    }
}

fun panePartitions(widthDp: Double, heightDp: Double, tabletop: Boolean): Int =
    if (labDeckPane(widthDp, heightDp, tabletop).twoPane) 2 else 1

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun rememberLabDeckPaneDirective(): PaneScaffoldDirective {
    val info = currentWindowAdaptiveInfoV2()
    val container = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val width = with(density) { container.width.toDp() }
    val height = with(density) { container.height.toDp() }
    val choice = labDeckPane(width.value.toDouble(), height.value.toDouble(), info.windowPosture.isTabletop)
    val base = calculatePaneScaffoldDirective(info)
    return remember(base, choice.twoPane, choice.spacerDp) {
        base.copy(
            maxHorizontalPartitions = if (choice.twoPane) 2 else 1,
            horizontalPartitionSpacerSize = choice.spacerDp.dp,
        )
    }
}

fun listPaneWidth(windowWidth: Dp): Dp = minOf(400.dp, windowWidth * 0.42f)

private fun round1(value: Double) = floor(value * 10.0 + 0.5) / 10.0
