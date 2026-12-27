package dev.heems.labdeck.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.ui.theme.LabDeckTypography

data class NavigationLayoutMetrics(
    val availableWidthPx: Int,
    val labelWidthsPx: List<Int>,
    val barSlotsFit: Boolean,
    val railFits: Boolean,
    val railWidthDp: Double,
)

@Composable
fun rememberNavigationLayoutMetrics(labels: List<String>): NavigationLayoutMetrics {
    val measurer = rememberTextMeasurer()
    val style = LabDeckTypography.labelLarge
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    val startInsetPx = insets.getLeft(density, layoutDirection)
    val endInsetPx = insets.getRight(density, layoutDirection)
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    val availableWidthPx = navigationAvailableWidthPx(windowWidthPx, startInsetPx, endInsetPx)
    val paddingPx = with(density) { NAVIGATION_LABEL_PADDING_DP.dp.roundToPx() }
    val railPaddingPx = with(density) { NAVIGATION_RAIL_PADDING_DP.dp.roundToPx() }
    val railSlotPx = with(density) { NAVIGATION_RAIL_MIN_DP.dp.roundToPx() } - startInsetPx
    val widths = labels.map { label ->
        measurer.measure(text = label, style = style, maxLines = 1, softWrap = false).size.width
    }
    val slotWidthPx = if (labels.isEmpty()) 0 else availableWidthPx / labels.size
    val longest = widths.maxOrNull() ?: 0
    val railFits = navigationLabelsFit(railSlotPx, widths, railPaddingPx)
    return NavigationLayoutMetrics(
        availableWidthPx = availableWidthPx,
        labelWidthsPx = widths,
        barSlotsFit = navigationLabelsFit(slotWidthPx, widths, paddingPx),
        railFits = railFits,
        railWidthDp = if (railFits) NAVIGATION_RAIL_MIN_DP else navigationRailWidthDp(longest, density.density, startInsetPx),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabDeckNavigationBar(
    selected: Destination,
    labels: Map<Destination, String>,
    onSelect: (Destination) -> Unit,
    metrics: NavigationLayoutMetrics,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val minTouchPx = with(density) { NAVIGATION_ITEM_MIN_DP.dp.roundToPx() }
    val paddingPx = with(density) { NAVIGATION_LABEL_PADDING_DP.dp.roundToPx() }
    val iconPillPx = with(density) { NAVIGATION_ICON_PILL_MIN_DP.dp.roundToPx() }
    val itemMins = metrics.labelWidthsPx.map { navigationItemMinWidthPx(it, paddingPx * 2, minTouchPx, iconPillPx) }
    val rows = navigationBarRowCount(metrics.availableWidthPx, itemMins)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 8.dp),
        ) {
            if (rows <= 1) {
                Row(
                    Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Destination.entries.forEachIndexed { index, item ->
                        val minWidth = with(density) { itemMins[index].toDp() }
                        LabDeckNavigationItem(
                            destination = item,
                            label = labels.getValue(item),
                            selected = selected == item,
                            onSelect = onSelect,
                            modifier = Modifier.widthIn(min = minWidth),
                        )
                    }
                }
            } else {
                FlowRow(
                    Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Destination.entries.forEachIndexed { index, item ->
                        val minWidth = with(density) { itemMins[index].toDp() }
                        LabDeckNavigationItem(
                            destination = item,
                            label = labels.getValue(item),
                            selected = selected == item,
                            onSelect = onSelect,
                            modifier = Modifier.widthIn(min = minWidth),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LabDeckNavigationRail(
    selected: Destination,
    labels: Map<Destination, String>,
    onSelect: (Destination) -> Unit,
    railWidthDp: Double,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .width(railWidthDp.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .selectableGroup()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Destination.entries.forEach { item ->
                LabDeckNavigationItem(
                    destination = item,
                    label = labels.getValue(item),
                    selected = selected == item,
                    onSelect = onSelect,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LabDeckNavigationItem(
    destination: Destination,
    label: String,
    selected: Boolean,
    onSelect: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onSelect(destination) }
            .semantics {
                this.selected = selected
                role = Role.Tab
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                )
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(if (selected) destination.filledIcon() else destination.outlinedIcon()),
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else content,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}
