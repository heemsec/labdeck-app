package dev.heems.labdeck.integrations

import dev.heems.labdeck.integrations.adguard.parseStats
import dev.heems.labdeck.integrations.adguard.parseStatus
import dev.heems.labdeck.integrations.homeassistant.HomeAssistant
import dev.heems.labdeck.integrations.homeassistant.wakePayload
import dev.heems.labdeck.integrations.homeassistant.wakeWatch
import dev.heems.labdeck.integrations.homeassistant.WakeWatch
import dev.heems.labdeck.integrations.kuma.KumaVerdict
import dev.heems.labdeck.integrations.kuma.UptimeKuma
import dev.heems.labdeck.integrations.kuma.parseHeartbeat
import dev.heems.labdeck.integrations.npm.NginxProxyManager
import dev.heems.labdeck.integrations.proxmox.PowerAction
import dev.heems.labdeck.integrations.proxmox.PowerGate
import dev.heems.labdeck.integrations.proxmox.Proxmox
import dev.heems.labdeck.integrations.proxmox.PveGuest
import dev.heems.labdeck.integrations.proxmox.powerGate
import dev.heems.labdeck.net.LanGate
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class IntegrationClientsTest {
    @Test
    fun wakeSendsUnicastToThePcAndTheWatchStopsWhenItIsOn() {
        val body = wakePayload("02-00-00-00-00-01", "192.168.1.10")
        assertTrue(body.contains("\"mac\":\"02:00:00:00:00:01\""))
        assertFalse(wakePayload("+f:00:5e:00:53:01", "192.168.1.10").contains("+"))
        assertTrue(body.contains("\"broadcast_address\":\"192.168.1.10\""))
        assertEquals(WakeWatch.Waiting, wakeWatch(0, "off"))
        assertEquals(WakeWatch.Up, wakeWatch(3_000, "on"))
        assertEquals(WakeWatch.TimedOut, wakeWatch(90_000, "off"))
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        server.start()
        try {
            val result = HomeAssistant(serverWire(server)).wakePc(server.url("/").toString(), "token-value", "02:00:00:00:00:01", "192.168.1.10")
            assertTrue(result is CallResult.Ok)
            val recorded = server.takeRequest()
            val sent = recorded.body.readUtf8()
            assertEquals("/api/services/wake_on_lan/send_magic_packet", recorded.path)
            assertEquals("Bearer token-value", recorded.getHeader("Authorization"))
            assertTrue(sent.contains("192.168.1.10"))
            assertFalse(sent.contains("token-value"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun eachIntegrationReportsAuthTimeoutAndMalformedJson() {
        assertEquals(CallFailure.UNAUTHORIZED, code(401))
        assertEquals(CallFailure.TIMEOUT, timeout())
        assertEquals(CallFailure.MALFORMED, malformed())
        val status = parseStatus("""{"running":true,"protection_enabled":false,"version":"v0.107.0"}""")
        assertEquals(false, status?.protectionEnabled)
        val stats = parseStats("""{"num_dns_queries":100,"num_blocked_filtering":25,"top_blocked_domains":[{"ads.example.lab":4}]}""")
        assertEquals(25, stats?.percentBlocked)
        assertEquals("ads.example.lab", stats?.topBlocked)
        assertEquals(KumaVerdict.DOWN, parseHeartbeat("""{"heartbeatList":{"1":[{"status":1},{"status":0}]}}""")?.verdict)
        assertEquals(KumaVerdict.PENDING, parseHeartbeat("""{"heartbeatList":{"1":[{"status":2}]}}""")?.verdict)
        assertEquals(KumaVerdict.MAINTENANCE, parseHeartbeat("""{"heartbeatList":{"1":[{"status":3}]}}""")?.verdict)
    }

    @Test
    fun powerActionsStayBehindTheConfirmGate() {
        assertEquals(PowerGate.NEEDS_POWER_TOKEN, powerGate(false, true, true))
        assertEquals(PowerGate.NEEDS_CONFIRM, powerGate(true, true, false))
        assertEquals(PowerGate.READY, powerGate(true, true, true))
        var called = false
        val wire = Wire {
            called = true
            CallResult.Ok(WireReply(200, "{}"))
        }
        val guest = PveGuest("qemu", 101, "pve1", "gateway", "stopped")
        val refused = Proxmox(wire).power("https://pve.example.lab:8006", "secret", true, false, guest, PowerAction.START)
        assertTrue(refused is CallResult.Failed)
        assertFalse(called)
    }

    @Test
    fun aSecretStaysOnTheOriginItWasSavedFor() {
        val stored = dev.heems.labdeck.widget.encodeOriginSecret("http://ha.example.lab:8123", "token-value")
        assertEquals("token-value", dev.heems.labdeck.widget.originSecretFor(stored, "http://ha.example.lab:8123/api/"))
        assertEquals(null, dev.heems.labdeck.widget.originSecretFor(stored, "http://other.example.lab:8123/"))
    }

    @Test
    fun wakeRejectsABroadcastTarget() {
        val gate = LanGate(resolver = { listOf("192.168.1.10") })
        assertEquals(null, dev.heems.labdeck.integrations.homeassistant.wakeTargetIssue(gate, "02:00:00:00:00:01", "192.168.1.10"))
        assertTrue(dev.heems.labdeck.integrations.homeassistant.wakeTargetIssue(gate, "02:00:00:00:00:01", "255.255.255.255") != null)
        assertTrue(dev.heems.labdeck.integrations.homeassistant.wakeTargetIssue(gate, "nope", "192.168.1.10") != null)
    }

    @Test
    fun gatedWireCapsTheBodyAndTimesOut() {
        val gate = LanGate(resolver = { listOf("192.168.1.20") })
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("x".repeat(80)))
        server.start()
        try {
            val origin = "http://ha.example.lab:${server.port}"
            val wire = GatedWire(
                gate,
                {
                OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                    .dns { listOf(java.net.InetAddress.getByName("127.0.0.1")) }
                    .build()
            },
                setOf("http://ha.example.lab:${server.port}"),
                callTimeoutSeconds = 5,
                bodyCap = 16,
            )
            val over = wire.exchange(WireRequest("$origin/", "GET"))
            assertEquals(CallFailure.OVERSIZE, (over as CallResult.Failed).failure)
        } finally {
            server.shutdown()
        }
        val stalled = MockWebServer()
        stalled.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        stalled.start()
        try {
            val wire = GatedWire(
                gate,
                {
                OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                    .dns { listOf(java.net.InetAddress.getByName("127.0.0.1")) }
                    .build()
            },
                setOf("http://ha.example.lab:${stalled.port}"),
                callTimeoutSeconds = 1,
            )
            val result = wire.exchange(WireRequest("http://ha.example.lab:${stalled.port}/", "GET"))
            assertEquals(CallFailure.TIMEOUT, (result as CallResult.Failed).failure)
        } finally {
            stalled.shutdown()
        }
        val blocked = GatedWire(LanGate(resolver = { listOf("203.0.113.5") }), { OkHttpClient() }, emptySet())
        val refused = blocked.exchange(WireRequest("https://example.com/", "GET"))
        assertEquals(CallFailure.BLOCKED, (refused as CallResult.Failed).failure)
    }

    @Test
    fun plainHttpIsRefusedUntilThatOriginIsOptedIn() {
        val gate = LanGate(resolver = { listOf("192.168.1.20") })
        var called = false
        val wire = GatedWire(gate, {
            called = true
            OkHttpClient()
        }, emptySet())
        val result = wire.exchange(WireRequest("http://adguard.example.lab/control/status", "GET"))
        assertEquals(CallFailure.CLEARTEXT, (result as CallResult.Failed).failure)
        assertFalse(called)
    }

    private fun code(status: Int): CallFailure {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(status).setBody("{}"))
        server.start()
        try {
            val result = HomeAssistant(serverWire(server)).state(server.url("/").toString(), "token", "binary_sensor.pc")
            return (result as CallResult.Failed).failure
        } finally {
            server.shutdown()
        }
    }

    private fun timeout(): CallFailure {
        val server = MockWebServer()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.start()
        try {
            val result = UptimeKuma(serverWire(server, timeoutSeconds = 1)).opinion(server.url("/").toString(), "home")
            return (result as CallResult.Failed).failure
        } finally {
            server.shutdown()
        }
    }

    private fun malformed(): CallFailure {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("not-json"))
        server.start()
        try {
            val result = NginxProxyManager(serverWire(server)).login(server.url("/").toString(), "lab@example.lab", "secret-value")
            return (result as CallResult.Failed).failure
        } finally {
            server.shutdown()
        }
    }
}

private fun serverWire(server: MockWebServer, timeoutSeconds: Long = 5): Wire = Wire { request ->
    val client = OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
        .callTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .build()
    val call = Request.Builder().url(request.url)
    request.headers.forEach { (name, value) -> call.header(name, value) }
    val type = "application/json".toMediaType()
    if (request.method == "GET") call.get() else call.method(request.method, (request.body ?: "").toRequestBody(type))
    try {
        client.newCall(call.build()).execute().use { response ->
            CallResult.Ok(WireReply(response.code, response.body?.string().orEmpty()))
        }
    } catch (cancelled: kotlin.coroutines.cancellation.CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        CallResult.Failed(failureFor(error))
    }
}
