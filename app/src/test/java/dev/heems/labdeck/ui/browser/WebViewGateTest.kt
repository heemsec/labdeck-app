package dev.heems.labdeck.ui.browser

import dev.heems.labdeck.net.EvalMode
import dev.heems.labdeck.net.HostResolver
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.LanPolicy
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.blockedLogFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class WebViewGateTest {
    @Test
    fun syntaxCheckNeverResolves() {
        val calls = AtomicInteger()
        val gate = LanGate(resolver = HostResolver {
            calls.incrementAndGet()
            listOf("192.168.1.20")
        })
        val decision = gate.checkSyntax("https://nas.lab/", asUrl = true)
        assertTrue(decision.allowed)
        assertEquals(0, calls.get())
    }

    @Test
    fun hostnameOpenResolvesOffTheCallingThread() = runBlocking {
        val gate = LanGate(resolver = HostResolver {
            check(!Thread.currentThread().name.contains("main", ignoreCase = true) || Thread.currentThread().name.contains("DefaultDispatcher"))
            listOf("192.168.1.20")
        })
        val decision = withContext(Dispatchers.IO) {
            gate.decide("https://nas.lab/", asUrl = true)
        }
        assertTrue(decision.allowed)
        assertEquals(listOf("192.168.1.20"), decision.connectIps)
    }

    @Test
    fun webViewPreflightRejectsMixedAnswers() {
        val gate = LanGate({ LanPolicy() }, HostResolver { listOf("192.168.1.20", "8.8.8.8") })
        assertTrue(gate.decide("nas.lab").allowed)
        assertFalse(interceptAllows(gate, "nas.lab"))
        assertFalse(gate.decide("nas.lab", EvalMode.WEBVIEW_PREFLIGHT).allowed)
    }

    @Test
    fun blockedLogDropsTheUrl() {
        val row = HostKey.from("https://x.lab:8123/api?access_token=SECRET#frag")!!.let {
            blockedLogFields(it.host, it.port, "BLOCKED_NOT_PRIVATE", "webview")
        }
        val stored = row.joinToString(" ")
        assertFalse(stored.contains("SECRET"))
        assertFalse(stored.contains("?"))
        assertFalse(stored.contains("/api"))
        assertEquals("x.lab", row[0])
        assertEquals("8123", row[1])
        assertEquals("webview", row[3])
    }
}
