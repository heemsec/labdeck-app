package dev.heems.labdeck.ui.panes

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import kotlin.math.floor

const val TWO_PANE_MIN_WIDTH_DP = 800.0
const val TWO_PANE_MIN_HEIGHT_DP = 480.0

data class PaneChoice(
    val twoPane: Boolean,
    val nav: String,
    val listDp: Double,
    val detailDp: Double,
    val spacerDp: Int,
)

/** A vertical separating hinge, in window dp. Absent on phones and tablets. */
data class VerticalHinge(val leftDp: Double, val widthDp: Double)

/** Two panes only at width >= 800dp, height >= 480dp, and not tabletop. A hinge only moves the split. */
fun labDeckPane(
    widthDp: Double,
    heightDp: Double,
    tabletop: Boolean,
    hinge: VerticalHinge? = null,
    layoutKnown: Boolean = true,
    railDp: Double = 80.0,
): PaneChoice {
    val bar = widthDp < 600.0 || heightDp < TWO_PANE_MIN_HEIGHT_DP || tabletop
    val rail = if (bar) 0.0 else railDp.coerceAtLeast(80.0)
    val two = layoutKnown && widthDp >= TWO_PANE_MIN_WIDTH_DP && heightDp >= TWO_PANE_MIN_HEIGHT_DP && !tabletop
    return if (two) {
        val hinged = hinge?.let { listBesideHinge(widthDp, rail, it) }
        val spacer = if (hinged != null) maxOf(24, floor(hinge.widthDp + 0.5).toInt()) else 24
        val list = hinged ?: balancedListWidth(widthDp, rail, spacer.toDouble())
        PaneChoice(true, "RAIL", list, round1(widthDp - rail - spacer - list), spacer)
    } else {
        PaneChoice(false, if (bar) "BAR" else "RAIL", round1(widthDp - rail), 0.0, 0)
    }
}

/** List width that ends at the hinge. Returns null when either pane would be under 200dp. */
internal fun listBesideHinge(widthDp: Double, railDp: Double, hinge: VerticalHinge): Double? {
    val list = hinge.leftDp - railDp
    val detail = widthDp - hinge.leftDp - hinge.widthDp
    if (list < 200.0 || detail < 200.0) return null
    return round1(list)
}

fun panePartitions(widthDp: Double, heightDp: Double, tabletop: Boolean): Int =
    if (labDeckPane(widthDp, heightDp, tabletop).twoPane) 2 else 1

/** A vertical separating hinge from [WindowLayoutInfo], or null when the window has none. */
fun verticalHingeOf(info: WindowLayoutInfo, density: Density): VerticalHinge? {
    val feature = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { fold ->
        fold.orientation == FoldingFeature.Orientation.VERTICAL && fold.isSeparating
    } ?: return null
    return with(density) {
        VerticalHinge(
            leftDp = feature.bounds.left.toDp().value.toDouble(),
            widthDp = feature.bounds.width().toDp().value.toDouble(),
        )
    }
}

/** Tabletop is a half-opened horizontal fold. It stays one pane. */
fun windowIsTabletop(info: WindowLayoutInfo): Boolean =
    info.displayFeatures.filterIsInstance<FoldingFeature>().any { fold ->
        fold.orientation == FoldingFeature.Orientation.HORIZONTAL && fold.state == FoldingFeature.State.HALF_OPENED
    }

@Composable
fun rememberLabDeckPane(railDp: Double = 80.0): PaneChoice {
    val context = LocalContext.current
    val density = LocalDensity.current
    val container = LocalWindowInfo.current.containerSize
    val layoutInfo by produceState<WindowLayoutInfo?>(null, context) {
        val activity = context.findActivity() ?: return@produceState
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { value = it }
    }
    val width = with(density) { container.width.toDp() }
    val height = with(density) { container.height.toDp() }
    val info = layoutInfo
    return labDeckPane(
        width.value.toDouble(),
        height.value.toDouble(),
        info?.let(::windowIsTabletop) == true,
        info?.let { verticalHingeOf(it, density) },
        layoutKnown = info != null,
        railDp = railDp,
    )
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun rememberLabDeckPaneDirective(choice: PaneChoice): PaneScaffoldDirective {
    val info = currentWindowAdaptiveInfoV2()
    val base = calculatePaneScaffoldDirective(info)
    return remember(base, choice.twoPane, choice.spacerDp) {
        base.copy(
            maxHorizontalPartitions = if (choice.twoPane) 2 else 1,
            horizontalPartitionSpacerSize = choice.spacerDp.dp,
        )
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** Split the space after the rail and gap evenly, keeping each pane at least 320 dp when the window allows it. */
fun balancedListWidth(widthDp: Double, railDp: Double, spacerDp: Double): Double {
    val remaining = widthDp - railDp - spacerDp
    val minPane = 320.0
    val half = remaining / 2.0
    val list = when {
        remaining < minPane * 2 -> half
        else -> half.coerceIn(minPane, remaining - minPane)
    }
    return round1(list)
}

fun listPaneWidth(windowWidth: Dp): Dp = balancedListWidth(windowWidth.value.toDouble(), 80.0, 24.0).dp

private fun round1(value: Double) = floor(value * 10.0 + 0.5) / 10.0
