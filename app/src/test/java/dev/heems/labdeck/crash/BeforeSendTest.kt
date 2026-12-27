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
        event.message = io.sentry.protocol.Message().apply { message = "nas.lab leaked" }
        event.contexts.setDevice(Device().apply {
            manufacturer = "Google"
            model = "Pixel"
            id = "device-id-should-drop"
        })
        event.contexts.setRuntime(io.sentry.protocol.SentryRuntime().apply {
            name = "Java"
            version = "17"
        })
        val sent = CrashReporting.scrubForSend(event, CrashScrubber { 0 })
        assertTrue(sent != null)
        assertNull(sent!!.getTag("host"))
        assertEquals("[redacted]", sent.exceptions!!.single().value)
        assertEquals("Google", sent.contexts.device?.manufacturer)
        assertNull(sent.contexts.device?.id)
        assertTrue(sent.tags.isNullOrEmpty())
        assertNull(sent.message)
        assertNull(sent.contexts.runtime)
        assertTrue(sent !== event)
    }

    @Test
    fun threadFramesDropSensitivePathsAndKeepAllowListedModules() {
        val event = SentryEvent()
        event.exceptions = listOf(
            io.sentry.protocol.SentryException().apply {
                type = "java.lang.IllegalStateException"
                value = "anr"
            },
        )
        event.threads = listOf(
            io.sentry.protocol.SentryThread().apply {
                name = "main"
                stacktrace = io.sentry.protocol.SentryStackTrace(
                    listOf(
                        io.sentry.protocol.SentryStackFrame().apply {
                            module = "dev.heems.labdeck.MainActivity"
                            function = "onCreate"
                            filename = "MainActivity.kt"
                            lineno = 12
                        },
                        io.sentry.protocol.SentryStackFrame().apply {
                            module = "com.evil.Tracker"
                            function = "send"
                            filename = "/data/user/0/app/files/nas.lab"
                            lineno = 4
                        },
                    ),
                )
            },
        )
        val sent = CrashReporting.scrubForSend(event, CrashScrubber { 0 })
        val frames = sent!!.threads!!.single().stacktrace!!.frames!!
        assertEquals(1, frames.size)
        assertEquals("dev.heems.labdeck.MainActivity", frames.single().module)
        assertEquals("MainActivity.kt", frames.single().filename)
    }
}
