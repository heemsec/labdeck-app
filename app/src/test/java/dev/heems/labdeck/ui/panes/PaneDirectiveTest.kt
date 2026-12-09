package dev.heems.labdeck.ui.panes

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])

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

    @Test
    fun allTwelvePaneVectorsMatch() {
        val root = JSONObject(javaClass.classLoader!!.getResource("launcher-vectors.json")!!.readText())
        val vectors = root.getJSONArray("vectors")
        var panes = 0
        for (index in 0 until vectors.length()) {
            val vector = vectors.getJSONObject(index)
            if (vector.getString("kind") != "pane") continue
            panes += 1
            val input = vector.getJSONObject("input")
            val expected = vector.getJSONObject("expected")
            val actual = labDeckPane(
                input.getDouble("windowWidthDp"),
                input.getDouble("windowHeightDp"),
                input.optBoolean("tabletop"),
            )
            assertEquals(vector.getString("id"), expected.getBoolean("twoPane"), actual.twoPane)
            assertEquals(vector.getString("id"), expected.getString("nav"), actual.nav)
            assertEquals(expected.getDouble("launcherPaneDp"), actual.listDp, 0.11)
            assertEquals(expected.getDouble("detailPaneDp"), actual.detailDp, 0.11)
        }
        assertEquals(12, panes)
    }
}
