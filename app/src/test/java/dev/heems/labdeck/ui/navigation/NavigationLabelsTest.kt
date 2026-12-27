package dev.heems.labdeck.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationLabelsTest {
    @Test
    fun labelsFitWhenEachSlotHasRoom() {
        assertTrue(navigationLabelsFit(slotWidthPx = 90, labelWidthsPx = listOf(70, 60, 55), horizontalPaddingPx = 8))
    }

    @Test
    fun labelsDoNotFitWhenOneLabelIsWiderThanItsSlot() {
        assertFalse(navigationLabelsFit(slotWidthPx = 64, labelWidthsPx = listOf(72, 50), horizontalPaddingPx = 8))
    }

    @Test
    fun availableWidthDropsHorizontalInsets() {
        assertEquals(328, navigationAvailableWidthPx(windowWidthPx = 360, leftInsetPx = 16, rightInsetPx = 16))
        assertEquals(0, navigationAvailableWidthPx(windowWidthPx = 20, leftInsetPx = 16, rightInsetPx = 16))
    }

    @Test
    fun aNarrowBarWrapsRatherThanDroppingLabels() {
        val items = listOf(96, 80, 76, 56, 84)
        assertEquals(1, navigationBarRowCount(availableWidthPx = 411, itemMinWidthsPx = items))
        assertEquals(2, navigationBarRowCount(availableWidthPx = 320, itemMinWidthsPx = items))
    }

    @Test
    fun theRailGrowsWhenTheLongestLabelNeedsMoreThan80Dp() {
        assertEquals(80.0, navigationRailWidthDp(longestLabelPx = 60, density = 1f), 0.0)
        assertTrue(navigationRailWidthDp(longestLabelPx = 136, density = 1f) > 80.0)
    }

    @Test
    fun itemWidthIncludesTheIconPillWhenTheLabelIsShort() {
        assertEquals(64, navigationItemMinWidthPx(labelWidthPx = 26, horizontalPaddingPx = 16, minTouchPx = 48, iconPillPx = 64))
        assertEquals(96, navigationItemMinWidthPx(labelWidthPx = 80, horizontalPaddingPx = 16, minTouchPx = 48, iconPillPx = 64))
    }
}
