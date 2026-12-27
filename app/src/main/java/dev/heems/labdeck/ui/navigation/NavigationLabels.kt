package dev.heems.labdeck.ui.navigation

/**
 * True when every destination label fits in its navigation slot.
 * A label that does not fit is hidden rather than broken or clipped mid-word.
 */
internal fun navigationLabelsFit(
    slotWidthPx: Int,
    labelWidthsPx: List<Int>,
    horizontalPaddingPx: Int,
): Boolean {
    if (slotWidthPx <= 0 || labelWidthsPx.isEmpty()) return false
    return labelWidthsPx.all { width -> width + horizontalPaddingPx <= slotWidthPx }
}
