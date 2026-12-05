package dev.heems.labdeck.checks

import dev.heems.labdeck.net.LanDns
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.LanInterceptor
import dev.heems.labdeck.net.LanPolicy
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpChecksTest {
    @Test
    fun codesBelow500AreUpAnd500IsNot() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(MockResponse().setResponseCode(500))
        server.start()
        try {
            val client = OkHttpClient()
            val ok = HttpChecks.execute(client, server.url("/ok").toString(), 2_000)
            val down = HttpChecks.execute(client, server.url("/down").toString(), 2_000)
            assertTrue(ok.success)
            assertEquals(204, ok.code)
            assertTrue(ok.latencyMs >= 0)
            assertTrue(!down.success)
            assertEquals(500, down.code)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun gatedClientDoesNotReachAPublicHost() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200))
        server.start()
        try {
            val gate = LanGate(policy = { LanPolicy(suffixes = setOf("lab")) })
            val client = OkHttpClient.Builder()
                .dns(LanDns(gate))
                .addInterceptor(LanInterceptor(gate) { _, _, _, _ -> })
                .build()
            val sample = HttpChecks.execute(client, "http://example.com/", 2_000)
            assertTrue(!sample.success)
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }
}
