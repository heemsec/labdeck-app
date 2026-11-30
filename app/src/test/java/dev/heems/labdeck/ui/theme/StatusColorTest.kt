package dev.heems.labdeck.ui.theme

import org.junit.Assert.assertNotEquals
import org.junit.Test

class StatusColorTest {
    @Test
    fun statusColorsStayOffTheBrandAccent() {
        assertNotEquals(LabDeckColors.darkPrimary, LabDeckStatus.dark.upForeground)
        assertNotEquals(LabDeckColors.darkPrimary, LabDeckStatus.dark.downForeground)
        assertNotEquals(LabDeckColors.lightPrimary, LabDeckStatus.light.upForeground)
        assertNotEquals(LabDeckStatus.dark.upBackground, LabDeckStatus.dark.downBackground)
    }
}
