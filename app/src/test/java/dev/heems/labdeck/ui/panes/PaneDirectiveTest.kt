package dev.heems.labdeck.ui.panes

import android.content.res.Configuration
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])

class PaneDirectiveTest {
    @Test
    fun anUnknownWindowLayoutStaysOnePane() {
        val waiting = labDeckPane(1280.0, 800.0, tabletop = false, layoutKnown = false)
        assertFalse(waiting.twoPane)
        val known = labDeckPane(1280.0, 800.0, tabletop = false, layoutKnown = true)
        assertTrue(known.twoPane)
        assertEquals("RAIL", known.nav)
        val tabletop = labDeckPane(1280.0, 800.0, tabletop = true, layoutKnown = true)
        assertFalse(tabletop.twoPane)
        assertEquals("BAR", tabletop.nav)
    }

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

    @Test
    fun windowSizeAfterAConfigurationChangeKeepsThe800By480Rule() {
        val controller = Robolectric.buildActivity(android.app.Activity::class.java).setup()
        val cases = listOf(
            Triple(360, 800, false),
            Triple(800, 360, false),
            Triple(600, 960, false),
            Triple(1280, 800, true),
            Triple(799, 800, false),
            Triple(800, 800, true),
        )
        for ((width, height, two) in cases) {
            val config = Configuration(controller.get().resources.configuration)
            config.screenWidthDp = width
            config.screenHeightDp = height
            controller.configurationChange(config)
            val applied = controller.get().resources.configuration
            val choice = labDeckPane(applied.screenWidthDp.toDouble(), applied.screenHeightDp.toDouble(), tabletop = false)
            assertEquals("$width x $height", two, choice.twoPane)
        }
    }

    @Test
    fun aSeparatingVerticalHingeMovesTheBoundaryAndAbsenceDoesNothing() {
        val plain = labDeckPane(1280.0, 800.0, tabletop = false, hinge = null)
        assertEquals(400.0, plain.listDp, 0.1)
        assertEquals(24, plain.spacerDp)
        val hinge = labDeckPane(1280.0, 800.0, tabletop = false, VerticalHinge(leftDp = 640.0, widthDp = 40.0))
        assertTrue(hinge.twoPane)
        assertEquals(560.0, hinge.listDp, 0.1)
        assertEquals(40, hinge.spacerDp)
        assertEquals(640.0, 80.0 + hinge.listDp, 0.1)
        val tabletop = labDeckPane(1280.0, 800.0, tabletop = true, VerticalHinge(leftDp = 640.0, widthDp = 40.0))
        assertFalse(tabletop.twoPane)
        val tooNarrow = labDeckPane(1280.0, 800.0, tabletop = false, VerticalHinge(leftDp = 100.0, widthDp = 12.0))
        assertEquals(plain.listDp, tooNarrow.listDp, 0.1)
        assertEquals(plain.spacerDp, tooNarrow.spacerDp)
    }
}
