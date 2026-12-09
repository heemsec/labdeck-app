package dev.heems.labdeck.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailBackTest {
    @Test
    fun backIsIgnoredWhenTheDetailIsOnAnotherTab() {
        assertFalse(detailBackEnabled("Settings", browserOpen = true, historyOpen = false, editorOpen = false, certOpen = false))
        assertTrue(detailBackEnabled("Dashboard", browserOpen = true, historyOpen = false, editorOpen = false, certOpen = false))
        assertFalse(detailBackEnabled("Services", browserOpen = false, historyOpen = false, editorOpen = false, certOpen = false))
    }
}
