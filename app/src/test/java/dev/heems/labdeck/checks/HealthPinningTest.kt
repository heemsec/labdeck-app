package dev.heems.labdeck.checks

import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.BoundHostInterceptor
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.HostKey
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class HealthPinningTest {
    @Test
    fun unapprovedHttpsDoesNotUsePlatformTrust() = runBlocking {
        val platform = AtomicInteger()
        val pinned = AtomicInteger()
        val http = OkHttpClient.Builder().addInterceptor {
            platform.incrementAndGet()
            throw IOException("platform trust")
        }.build()
        val sample = healthHttpSample(
            url = "https://192.0.2.1/",
            timeout = 500,
            http = http,
            pinnedClient = {
                pinned.incrementAndGet()
                throw IOException("pinned")
            },
            certProbe = CertProbe(LanGate()) { _, _, _, _ -> },
            hasPin = { false },
        )
        assertFalse(sample.success)
        assertEquals(0, platform.get())
        assertEquals(0, pinned.get())
    }

    @Test
    fun approvedHttpsUsesThePinnedClient() = runBlocking {
        val platform = AtomicInteger()
        val pinned = AtomicInteger()
        val http = OkHttpClient.Builder().addInterceptor {
            platform.incrementAndGet()
            throw IOException("platform trust")
        }.build()
        val sample = healthHttpSample(
            url = "https://192.168.1.20/",
            timeout = 500,
            http = http,
            pinnedClient = {
                pinned.incrementAndGet()
                OkHttpClient.Builder().addInterceptor { throw IOException("pinned client") }.build()
            },
            certProbe = CertProbe(LanGate()) { _, _, _, _ -> },
            hasPin = { true },
        )
        assertFalse(sample.success)
        assertEquals(0, platform.get())
        assertEquals(1, pinned.get())
    }

    @Test
    fun redirectGuardNeverReachesAForeignHost() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200))
        server.start()
        try {
            val client = OkHttpClient.Builder()
                .addInterceptor(BoundHostInterceptor(HostKey.of("nas.lab", 443)))
                .build()
            val failed = runCatching {
                client.newCall(Request.Builder().url(server.url("/")).build()).execute()
            }.exceptionOrNull()
            assertTrue(failed is IOException)
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }
}
