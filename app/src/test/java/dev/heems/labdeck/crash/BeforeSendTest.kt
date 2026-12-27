package dev.heems.labdeck.crash

import io.sentry.SentryEvent
import io.sentry.protocol.Device
import io.sentry.protocol.SentryException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeforeSendTest {
    @Test
    fun beforeSendDropsTagsAndKeepsOnlyTheScrubbedMessage() {
        val event = SentryEvent()
        event.exceptions = listOf(
            SentryException().apply {
                type = "java.lang.IllegalStateException"
                value = "failed for nas.lab"
            },
        )
        event.setTag("host", "nas.lab")
        event.contexts.setDevice(Device().apply {
            manufacturer = "Google"
            model = "Pixel"
            id = "device-id-should-drop"
        })
        val sent = CrashReporting.scrubForSend(event, CrashScrubber { 0 })
        assertTrue(sent != null)
        assertNull(sent!!.getTag("host"))
        assertEquals("[redacted]", sent.exceptions!!.single().value)
        assertEquals("Google", sent.contexts.device?.manufacturer)
        assertNull(sent.contexts.device?.id)
        assertTrue(sent.tags.isNullOrEmpty())
    }
}
