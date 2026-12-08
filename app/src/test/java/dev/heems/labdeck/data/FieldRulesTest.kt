package dev.heems.labdeck.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldRulesTest {
    @Test
    fun serviceFieldsRejectBadUrlsPortsAndTags() {
        val bad = validateServiceFields(" ", "ftp://nas.example.lab", "ok, bad tag!", "10", "10")
        assertTrue(bad.any { it.field == "name" })
        assertTrue(bad.any { it.field == "url" })
        assertTrue(bad.any { it.field == "tags" })
        assertTrue(bad.any { it.field == "timeout" })
        val port = validateServiceFields("Nas", "https://nas.example.lab:70000/", "dns", "5000", "1000")
        assertTrue(port.any { it.field == "url" })
        assertTrue(validateServiceFields("Nas", "https://nas.example.lab/", "dns, media", "5000", "1000").isEmpty())
    }

    @Test
    fun quietHoursAndProbeHost() {
        assertNull(quietHoursIssue(22 * 60, 7 * 60))
        assertNull(quietHoursIssue(10, 10))
        assertEquals("Set both quiet hours, or clear them.", quietHoursIssue(10, null))
        assertNull(validateProbeHost("nas.example.lab"))
        assertTrue(validateProbeHost("https://nas.example.lab") != null)
        assertTrue(validateProbeHost("nas lab") != null)
    }
}
