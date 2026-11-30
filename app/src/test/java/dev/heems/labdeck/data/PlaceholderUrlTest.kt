package dev.heems.labdeck.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceholderUrlTest {
    @Test
    fun onlyExampleLabSkipsLiveChecks() {
        assertTrue(isPlaceholderUrl("https://example.lab"))
        assertTrue(isPlaceholderUrl("http://example.lab/admin"))
        assertFalse(isPlaceholderUrl("http://192.168.1.1"))
        assertFalse(isPlaceholderUrl("https://192.168.1.10/"))
        assertFalse(isPlaceholderUrl("https://nas.lab/"))
    }
}
