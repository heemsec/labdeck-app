package dev.heems.labdeck.ui.navigation

import kotlin.math.ceil
import kotlin.math.max

const val NAVIGATION_RAIL_MIN_DP = 80.0
const val NAVIGATION_ITEM_MIN_DP = 48.0
const val NAVIGATION_LABEL_PADDING_DP = 8.0
const val NAVIGATION_RAIL_PADDING_DP = 16.0
/** Icon 24 dp plus 16 dp pill padding on each side, plus 4 dp item padding on each side. */
const val NAVIGATION_ICON_PILL_MIN_DP = 64.0

/**
 * True when every destination label fits in an equal navigation slot.
 * A label that does not fit needs a wider item, a second row, or a wider rail.
 */
internal fun navigationLabelsFit(
    slotWidthPx: Int,
    labelWidthsPx: List<Int>,
    horizontalPaddingPx: Int,
): Boolean {
    if (slotWidthPx <= 0 || labelWidthsPx.isEmpty()) return false
    return labelWidthsPx.all { width -> width + horizontalPaddingPx <= slotWidthPx }
}

/** Minimum width of one destination, in px, so the full label and icon pill stay on one line. */
internal fun navigationItemMinWidthPx(
    labelWidthPx: Int,
    horizontalPaddingPx: Int,
    minTouchPx: Int,
    iconPillPx: Int = 0,
): Int = max(minTouchPx, max(iconPillPx, labelWidthPx + horizontalPaddingPx))

/**
 * How many rows the bar needs when items keep their full label width.
 * A single item wider than the bar still occupies its own row.
 */
internal fun navigationBarRowCount(
    availableWidthPx: Int,
    itemMinWidthsPx: List<Int>,
): Int {
    if (itemMinWidthsPx.isEmpty()) return 0
    if (availableWidthPx <= 0) return itemMinWidthsPx.size
    var rows = 1
    var used = 0
    itemMinWidthsPx.forEach { width ->
        val item = width.coerceAtLeast(1)
        if (used > 0 && used + item > availableWidthPx) {
            rows += 1
            used = item
        } else {
            used += item
        }
    }
    return rows
}

/** Rail width that keeps the longest label on one line, and never below 80 dp. */
internal fun navigationRailWidthDp(
    longestLabelPx: Int,
    density: Float,
    startInsetPx: Int = 0,
): Double {
    if (density <= 0f) return NAVIGATION_RAIL_MIN_DP
    val needed = (startInsetPx + longestLabelPx) / density + NAVIGATION_RAIL_PADDING_DP
    return max(NAVIGATION_RAIL_MIN_DP, ceil(needed * 10.0) / 10.0)
}

/** Width left for the bar after horizontal system insets. */
internal fun navigationAvailableWidthPx(
    windowWidthPx: Int,
    leftInsetPx: Int,
    rightInsetPx: Int,
): Int = (windowWidthPx - leftInsetPx.coerceAtLeast(0) - rightInsetPx.coerceAtLeast(0)).coerceAtLeast(0)
