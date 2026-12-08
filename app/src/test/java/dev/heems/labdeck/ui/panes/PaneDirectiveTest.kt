package dev.heems.labdeck.ui.panes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaneDirectiveTest {
    @Test
    fun twoPanesOnlyAtTheDecidedSize() {
        assertEquals(1, panePartitions(799.0, 480.0, false))
        assertEquals(2, panePartitions(800.0, 480.0, false))
        assertEquals(1, panePartitions(800.0, 479.0, false))
        assertEquals(1, panePartitions(932.0, 704.0, true))
        val inner = labDeckPane(932.57, 704.0, false)
        assertTrue(inner.twoPane)
        assertEquals("RAIL", inner.nav)
        assertEquals(392.0, inner.listDp, 0.1)
        val cover = labDeckPane(475.43, 751.24, false)
        assertFalse(cover.twoPane)
        assertEquals("BAR", cover.nav)
    }
}
