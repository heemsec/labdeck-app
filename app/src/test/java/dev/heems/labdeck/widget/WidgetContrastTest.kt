package dev.heems.labdeck.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetContrastTest {
    @Test
    fun statusInksClearFourPointFiveOnBothSurfaces() {
        val inks = listOf(WidgetInks.up, WidgetInks.slow, WidgetInks.down, WidgetInks.unknown)
        inks.forEach { ink ->
            assertTrue(contrastRatio(ink.day, WidgetInks.LIGHT_SURFACE) >= 4.5)
            assertTrue(contrastRatio(ink.night, WidgetInks.DARK_SURFACE) >= 4.5)
        }
    }

    @Test
    fun pushWaitsAMinuteUnlessForced() {
        val clock = WidgetPushClock()
        assertTrue(pushWidget(clock, now = 1_000, hash = 1, force = false) { } )
        assertTrue(!pushWidget(clock, now = 2_000, hash = 2, force = false) { })
        assertTrue(pushWidget(clock, now = 2_000, hash = 2, force = true) { })
    }

    @Test
    fun staleCopyIncludesAnAsOfTime() {
        assertTrue(asOfLabel(0).contains("as of"))
    }

    @Test
    fun awayFollowsHomeAndTheShortWidgetDoesNotAddRows() {
        assertTrue(widgetIsAway(home = false, vpn = false, permitted = true))
        assertTrue(!widgetIsAway(home = true, vpn = false, permitted = true))
        assertEquals(0, widgetRowBudget(110f))
        assertEquals(4, widgetRowBudget(250f))
    }
}
