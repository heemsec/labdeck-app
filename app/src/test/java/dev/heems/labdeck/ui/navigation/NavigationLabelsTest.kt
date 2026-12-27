package dev.heems.labdeck.ui.navigation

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
}
