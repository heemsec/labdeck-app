package dev.heems.labdeck.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StatusColorTest {
    @Test
    fun statusColorsMatchTheDesignBrief() {
        assertEquals(Color(0xFFC2EEB9), LabDeckStatus.dark.upForeground)
        assertEquals(Color(0xFF183C17), LabDeckStatus.dark.upBackground)
        assertEquals(Color(0xFFF3BE62), LabDeckStatus.dark.slowForeground)
        assertEquals(Color(0xFF322000), LabDeckStatus.dark.slowBackground)
        assertEquals(Color(0xFFFFDAD6), LabDeckStatus.dark.downForeground)
        assertEquals(Color(0xFF93000A), LabDeckStatus.dark.downBackground)
        assertEquals(Color(0xFF1B5E1B), LabDeckStatus.light.upForeground)
        assertEquals(Color(0xFFC2EEB9), LabDeckStatus.light.upBackground)
        assertNotEquals(LabDeckColors.darkPrimary, LabDeckStatus.dark.upForeground)
        assertEquals(Color(0xFF5B49CB), labDeckLightColorScheme().surfaceTint)
    }
}
