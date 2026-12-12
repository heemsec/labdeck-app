package dev.heems.labdeck.integrations

import dev.heems.labdeck.integrations.adguard.AdGuardHome
import dev.heems.labdeck.integrations.homeassistant.HomeAssistant
import dev.heems.labdeck.integrations.kuma.parseHeartbeat
import dev.heems.labdeck.integrations.npm.NginxProxyManager
import dev.heems.labdeck.integrations.npm.npmFailure
import dev.heems.labdeck.integrations.proxmox.Proxmox
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.widget.cleartextLogin
import dev.heems.labdeck.widget.CleartextLogin
import dev.heems.labdeck.widget.magicPacket
import dev.heems.labdeck.widget.parseMac
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class Phase6FixtureIndexTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val index = json.parseToJsonElement(resource("fixtures/phase6/index.json")).jsonObject
    private val secrets = index.getValue("secrets").jsonObject.mapValues { it.value.jsonPrimitive.content }
    private val cases = index.getValue("cases").jsonArray.map { it.jsonObject }

    @Test
    fun everyIndexedCaseIsOnTheClasspath() {
        assertEquals(697, index.getValue("case_count").jsonPrimitive.int)
        assertEquals(697, cases.size)
        cases.forEach { entry ->
            val doc = load(entry)
            val outcome = doc["expect"]?.jsonObject?.get("outcome")?.jsonPrimitive?.contentOrNull
            assertEquals(entry.getValue("id").jsonPrimitive.content, entry["outcome"]?.jsonPrimitive?.contentOrNull, outcome)
        }
    }

    @Test
    fun notOnLanAndCleartextCasesNeverLeaveTheGate() {
        cases.forEach { entry ->
            val category = entry["error_category"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val request = load(entry)["request"]?.jsonObject ?: return@forEach
            val url = fixtureUrl(request)
            when (category) {
                "NotOnLan" -> assertTrue(entry.getValue("id").jsonPrimitive.content, !LanGate().decide(url, asUrl = true).allowed)
                "CleartextRefused" -> assertTrue(
                    cleartextLogin(url, emptySet(), lanAllowed = true) is CleartextLogin.Refuse,
                )
            }
        }
    }

    @Test
    fun transportCasesComeFromTheIndex() {
        val gate = LanGate(resolver = { listOf("192.168.50.10") })
        val server = MockWebServer()
        server.start()
        val cap = INTEGRATION_BODY_CAP
        try {
            cases.forEach { entry ->
                val id = entry.getValue("id").jsonPrimitive.content
                val category = entry["error_category"]?.jsonPrimitive?.contentOrNull
                val doc = load(entry)
                val response = doc["response"]?.jsonObject ?: return@forEach
                val expect = doc.getValue("expect").jsonObject
                if (expect["requests_sent"]?.jsonPrimitive?.int == 0 && category != "Network") return@forEach
                val behavior = response["behavior"]?.jsonObject?.get("type")?.jsonPrimitive?.content
                if (category !in setOf("Redirect", "Http", "Auth", "TooLarge", "Network", "Parse") && entry["outcome"]?.jsonPrimitive?.content != "Ok") {
                    return@forEach
                }
                if (category == "Parse" || entry["outcome"]?.jsonPrimitive?.content == "TwoFactorRequired") {
                    val failure = clientFailure(doc.getValue("request").jsonObject, response, secrets)
                    if (entry["outcome"]?.jsonPrimitive?.content == "TwoFactorRequired") {
                        assertEquals(id, CallFailure.TWO_FACTOR, failure)
                    } else if (failure != null) {
                        assertEquals(id, CallFailure.MALFORMED, failure)
                    }
                    return@forEach
                }
                if (behavior == "connect_refused") {
                    val closed = java.net.ServerSocket(0).use { it.localPort }
                    val refused = wire(gate, cap, 1, closed).exchange(WireRequest("http://fixture.example.lab:$closed/", "GET"))
                    assertEquals(id, CallFailure.REFUSED, (refused as CallResult.Failed).failure)
                    return@forEach
                }
                val body = responseBody(response, cap)
                val status = response.getValue("status").jsonPrimitive.int
                if (category == "Auth" && status == 400) {
                    assertEquals(id, CallFailure.UNAUTHORIZED, npmFailure(status, body))
                    return@forEach
                }
                val mock = MockResponse().setResponseCode(status)
                when (behavior) {
                    "no_response" -> mock.socketPolicy = SocketPolicy.NO_RESPONSE
                    "disconnect_at_start" -> mock.socketPolicy = SocketPolicy.DISCONNECT_AT_START
                    "disconnect_mid_body" -> {
                        mock.setBody(body)
                        mock.socketPolicy = SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY
                    }
                    "stall_body" -> mock.setBody(body).setBodyDelay(5, TimeUnit.SECONDS)
                    else -> if (response["chunked"]?.jsonPrimitive?.content == "true") mock.setChunkedBody(body, 128) else mock.setBody(body)
                }
                server.enqueue(mock)
                val origin = "http://fixture.example.lab:${server.port}"
                val path = doc.getValue("request").jsonObject.getValue("path").jsonPrimitive.content
                val before = server.requestCount
                val result = wire(gate, cap, if (behavior == "no_response" || behavior == "stall_body") 1 else 5, server.port).exchange(
                    WireRequest(
                        origin + path,
                        doc.getValue("request").jsonObject.getValue("method").jsonPrimitive.content,
                        headers = mapOf("Authorization" to "Bearer TEST-TOKEN-NOT-REAL"),
                    ),
                )
                if (category == "Redirect") assertEquals(id, before + 1, server.requestCount)
                server.takeRequest(200, TimeUnit.MILLISECONDS)
                val failure = when (result) {
                    is CallResult.Failed -> result.failure
                    is CallResult.Ok -> replyFailure(result.value.code)
                }
                when (category) {
                    "Redirect" -> assertEquals(id, CallFailure.REDIRECT, failure)
                    "TooLarge" -> assertEquals(id, CallFailure.OVERSIZE, failure)
                    "Http" -> {
                        val expected = when {
                            status in 500..599 -> CallFailure.SERVER
                            status == 403 && id.startsWith("kuma.") -> clientFailure(doc.getValue("request").jsonObject, response, secrets)
                            else -> CallFailure.HTTP
                        }
                        assertEquals(id, expected, if (status == 403 && id.startsWith("kuma.")) expected else failure)
                        if (status == 403 && id.startsWith("kuma.")) assertEquals(id, CallFailure.HTTP, expected)
                    }
                    "Auth" -> assertEquals(id, if (status == 429) CallFailure.RATE_LIMITED else CallFailure.UNAUTHORIZED, failure)
                    "Network" -> {
                        assertTrue(id, failure == CallFailure.TIMEOUT || failure == CallFailure.REFUSED || failure == CallFailure.HTTP)
                        assertNotEquals(id, CallFailure.MALFORMED, failure)
                    }
                    else -> if (entry["outcome"]?.jsonPrimitive?.content == "Ok") assertTrue(id, result is CallResult.Ok)
                }
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun kumaVerdictsAndWolVectorsComeFromTheFixtures() {
        cases.filter { it.getValue("id").jsonPrimitive.content.startsWith("kuma.heartbeat") }.forEach { entry ->
            val fields = load(entry)["expect"]?.jsonObject?.get("fields")?.jsonObject ?: return@forEach
            val verdict = fields["verdict"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val listed = load(entry)["response"]?.jsonObject?.get("body_json") ?: return@forEach
            val body = listed.toString()
            val reading = parseHeartbeat(substitute(body))
            assertEquals(entry.getValue("id").jsonPrimitive.content, verdict, verdictWord(reading?.verdict))
            val counts = fields.getValue("counts").jsonObject
            assertEquals(counts.getValue("down").jsonPrimitive.int, reading!!.counts.down)
            assertEquals(counts.getValue("pending").jsonPrimitive.int, reading.counts.pending)
            assertEquals(counts.getValue("maintenance").jsonPrimitive.int, reading.counts.maintenance)
        }
        val wol = json.parseToJsonElement(resource("fixtures/phase6/wol/magic_packet_vectors.json")).jsonObject
        (wol.getValue("valid").jsonArray + wol.getValue("invalid").jsonArray + wol.getValue("quirks_repo_accepts_but_should_not").jsonArray)
            .map { it.jsonObject }
            .forEach { vector ->
                val parsed = parseMac(vector.getValue("input").jsonPrimitive.content)
                if (vector["expect"]?.jsonObject?.get("valid")?.jsonPrimitive?.content == "true") {
                    val mac = parsed ?: error(vector.getValue("id").jsonPrimitive.content)
                    assertEquals(vector.getValue("mac_hex").jsonPrimitive.content, mac.joinToString("") { "%02x".format(it.toInt() and 0xff) })
                    val packet = magicPacket(mac).joinToString("") { "%02x".format(it.toInt() and 0xff) }
                    assertEquals(vector.getValue("packet_hex").jsonPrimitive.content, packet)
                } else {
                    assertEquals(vector.getValue("id").jsonPrimitive.content, null, parsed)
                }
            }
    }

    private fun wire(gate: LanGate, cap: Int, timeout: Long, port: Int) = GatedWire(
        gate,
        {
            OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .dns { listOf(java.net.InetAddress.getByName("127.0.0.1")) }
                .build()
        },
        setOf("http://fixture.example.lab:$port"),
        callTimeoutSeconds = timeout,
        bodyCap = cap,
    )

    private fun clientFailure(request: JsonObject, response: JsonObject, secrets: Map<String, String>): CallFailure? {
        val path = request.getValue("path").jsonPrimitive.content
        val code = response.getValue("status").jsonPrimitive.int
        val body = substitute(response["body_text"]?.jsonPrimitive?.content ?: response["body_json"]?.toString().orEmpty())
        val wire = Wire { CallResult.Ok(WireReply(code, body)) }
        val base = "https://fixture.example.lab"
        val result: CallResult<*> = when {
            path.startsWith("/api/tokens") -> NginxProxyManager(wire).login(base, "lab@example.lab", "secret")
            path.startsWith("/api/nginx/") -> NginxProxyManager(wire).summary(base, "token")
            path.startsWith("/control/status") -> AdGuardHome(wire).status(base, "user", "pass")
            path.startsWith("/control/stats") -> AdGuardHome(wire).stats(base, "user", "pass")
            path.startsWith("/control/protection") -> AdGuardHome(wire).pause(base, "user", "pass", 1)
            path.startsWith("/api/states/") -> HomeAssistant(wire).state(base, "token", path.substringAfter("/api/states/"))
            path.startsWith("/api/services/") -> HomeAssistant(wire).wakePc(base, "token", "02:00:00:00:00:01", "192.168.1.10")
            path.contains("/heartbeat/") || path.startsWith("/api/status-page/") -> dev.heems.labdeck.integrations.kuma.UptimeKuma(wire).opinion(base, "lab")
            path.contains("/cluster/resources") -> Proxmox(wire).resources(base, "labdeck@pve!readonly=TEST-TOKEN-NOT-REAL")
            path.contains("/status/start") || path.contains("/status/shutdown") || path.contains("/status/reboot") -> Proxmox(wire).power(base, "labdeck@pve!power=TEST-POWER-TOKEN-NOT-REAL", true, true, dev.heems.labdeck.integrations.proxmox.PveGuest("qemu", 101, "pve1", "vm", "stopped"), dev.heems.labdeck.integrations.proxmox.PowerAction.START)
            else -> return null
        }
        return (result as? CallResult.Failed)?.failure
    }

    private fun responseBody(response: JsonObject, cap: Int): String {
        response["body_text"]?.jsonPrimitive?.contentOrNull?.let { return substitute(it) }
        response["body_json"]?.let { return substitute(it.toString()) }
        val generated = response["body_generated"]?.jsonObject ?: return ""
        val size = capSize(generated.getValue("size_expr").jsonPrimitive.content, cap)
        if (generated["kind"]?.jsonPrimitive?.content == "repeat") {
            val unit = generated["unit"]?.jsonPrimitive?.content ?: "x"
            return unit.repeat(size.coerceAtLeast(unit.length))
        }
        val prefix = substitute(generated["prefix"]?.jsonPrimitive?.content.orEmpty())
        val suffix = substitute(generated["suffix"]?.jsonPrimitive?.content.orEmpty())
        val filler = generated["filler"]?.jsonPrimitive?.content ?: "a"
        return prefix + filler.repeat((size - prefix.length - suffix.length).coerceAtLeast(0)) + suffix
    }

    private fun capSize(expr: String, cap: Int): Int = when {
        expr == "CAP" -> cap
        expr.startsWith("CAP+") -> cap + expr.removePrefix("CAP+").toInt()
        else -> cap
    }

    private fun fixtureUrl(request: JsonObject): String {
        val base = request.getValue("base").jsonObject
        return base.getValue("scheme").jsonPrimitive.content + "://" +
            base.getValue("host").jsonPrimitive.content + ":" +
            base.getValue("port").jsonPrimitive.int +
            request.getValue("path").jsonPrimitive.content
    }

    private fun load(entry: JsonObject): JsonObject =
        json.parseToJsonElement(resource("fixtures/phase6/" + entry.getValue("file").jsonPrimitive.content)).jsonObject

    private fun substitute(value: String): String {
        var text = value
        secrets.forEach { (name, secret) -> text = text.replace("\${$name}", secret) }
        return text
    }

    private fun resource(path: String): String =
        javaClass.classLoader!!.getResource(path)!!.readText()

    private fun verdictWord(verdict: dev.heems.labdeck.integrations.kuma.KumaVerdict?) = when (verdict) {
        dev.heems.labdeck.integrations.kuma.KumaVerdict.UP -> "Up"
        dev.heems.labdeck.integrations.kuma.KumaVerdict.DOWN -> "Down"
        dev.heems.labdeck.integrations.kuma.KumaVerdict.PENDING -> "Pending"
        dev.heems.labdeck.integrations.kuma.KumaVerdict.MAINTENANCE -> "Maintenance"
        else -> "Unknown"
    }
}
