package dev.heems.labdeck.ui.icons

import dev.heems.labdeck.net.HostResolver
import dev.heems.labdeck.net.LanGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconCaptureTest {
    @Test
    fun iconCaptureStaysOnTheServiceLanHost() {
        val lan = LanGate(resolver = HostResolver { listOf("192.168.1.20") })
        assertTrue(iconCaptureAllowed("https://nas.example.lab/", "https://nas.example.lab/", lan))
        assertFalse(iconCaptureAllowed("https://cdn.example/", "https://nas.example.lab/", lan))
        val public = LanGate(resolver = HostResolver { listOf("203.0.113.10") })
        assertFalse(iconCaptureAllowed("https://nas.example.lab/favicon.ico", "https://nas.example.lab/", public))
        assertFalse(iconCaptureAllowed(null, "https://nas.example.lab/", lan))
    }
}
