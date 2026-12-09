package dev.heems.labdeck.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailBackTest {
    @Test
    fun backIsIgnoredWhenTheDetailIsOnAnotherTab() {
        assertFalse(detailBackEnabled("Settings", browserOpen = true, historyOpen = false, editorOpen = false, certOpen = false))
        assertTrue(detailBackEnabled("Dashboard", browserOpen = true, historyOpen = false, editorOpen = false, certOpen = false))
        assertFalse(detailBackEnabled("Services", browserOpen = false, historyOpen = false, editorOpen = false, certOpen = false))
        assertEquals("nas", browserShownId("Dashboard", "nas"))
        assertEquals("nas", browserShownId("Services", "nas"))
        assertNull(browserShownId("Settings", "nas"))
        assertNull(browserShownId("Devices", "nas"))
        assertNull(browserShownId("Tools", "nas"))
        assertNull(browserShownId("Dashboard", "nas", covered = true))
    }
}
