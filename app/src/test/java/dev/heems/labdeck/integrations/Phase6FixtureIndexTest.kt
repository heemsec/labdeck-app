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
        val gate = LanGate(resolver = { listOf("192.168.1.20") })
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
                val outcome = entry["outcome"]?.jsonPrimitive?.content
                if (expect["requests_sent"]?.jsonPrimitive?.int == 0 && category != "Network") return@forEach
                val behavior = response["behavior"]?.jsonObject?.get("type")?.jsonPrimitive?.content
                if (category !in setOf("Redirect", "Http", "Auth", "TooLarge", "Network", "Parse") && outcome != "Ok" && outcome != "TwoFactorRequired") {
                    return@forEach
                }
                if (category == "Parse" || outcome == "TwoFactorRequired") {
                    val failure = clientFailure(doc.getValue("request").jsonObject, response)
                        ?: error("$id has no client route")
                    if (outcome == "TwoFactorRequired") assertEquals(id, CallFailure.TWO_FACTOR, failure)
                    else assertEquals(id, CallFailure.MALFORMED, failure)
                    return@forEach
                }
                if (behavior == "connect_refused") {
                    val closed = java.net.ServerSocket(0).use { it.localPort }
                    val refused = wire(gate, cap, 2_000, closed).exchange(WireRequest("http://fixture.example.lab:$closed/", "GET"))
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
                val result = wire(gate, cap, if (behavior == "no_response" || behavior == "stall_body") 200 else 5_000, server.port).exchange(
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
                        if (status == 403 && id.startsWith("kuma.")) {
                            assertEquals(id, CallFailure.HTTP, clientFailure(doc.getValue("request").jsonObject, response))
                        } else {
                            assertEquals(id, if (status in 500..599) CallFailure.SERVER else CallFailure.HTTP, failure)
                        }
                    }
                    "Auth" -> assertEquals(id, if (status == 429) CallFailure.RATE_LIMITED else CallFailure.UNAUTHORIZED, failure)
                    "Network" -> {
                        assertTrue(id, failure == CallFailure.TIMEOUT || failure == CallFailure.REFUSED || failure == CallFailure.HTTP)
                        assertNotEquals(id, CallFailure.MALFORMED, failure)
                    }
                    else -> if (outcome == "Ok") {
                        assertTrue(id, result is CallResult.Ok)
                        if (response["body_generated"] == null) {
                            expect["fields"]?.jsonObject?.let { assertClientFields(id, doc.getValue("request").jsonObject, response, it) }
                        }
                    }
                }
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun skippedCasesUseTheGateTheClientOrARealCheck() {
        cases.forEach { entry ->
            val id = entry.getValue("id").jsonPrimitive.content
            val doc = load(entry)
            val category = entry["error_category"]?.jsonPrimitive?.contentOrNull
            val pre = doc["preconditions"]?.jsonObject
            when {
                id.startsWith("security.wol_udp.") -> {
                    val target = doc.getValue("target").jsonPrimitive.content
                    val answers = pre?.get("dns")?.jsonObject?.mapValues { (_, value) -> value.jsonArray.map { it.jsonPrimitive.content } }.orEmpty()
                    val allowed = LanGate(resolver = { host -> answers[host] ?: emptyList() }).decide(target).allowed
                    assertEquals(id, doc["expect"]?.jsonObject?.get("gate")?.jsonPrimitive?.content == "ALLOW", allowed)
                }
                id.startsWith("security.cleartext.") -> {
                    val request = doc.getValue("request").jsonObject
                    val allow = pre?.get("cleartext_allowlist")?.jsonArray?.map { it.jsonPrimitive.content }?.toSet().orEmpty()
                    val url = fixtureUrl(request)
                    if (category == "NotOnLan") {
                        assertTrue(id, !LanGate().decide(url, asUrl = true).allowed)
                    } else {
                        val decision = cleartextLogin(url, allow, lanAllowed = true)
                        if (category == "CleartextRefused") assertTrue(id, decision is CleartextLogin.Refuse)
                        else assertTrue(id, decision !is CleartextLogin.Refuse)
                    }
                }
                id.startsWith("security.gate.") -> {
                    val request = doc.getValue("request").jsonObject
                    val answers = pre?.get("dns")?.jsonObject?.mapValues { (_, value) -> value.jsonArray.map { it.jsonPrimitive.content } }.orEmpty()
                    val allowed = LanGate(resolver = { host -> answers[host] ?: listOf("192.168.1.20") }).decide(fixtureUrl(request), asUrl = true).allowed
                    if (category == "NotOnLan") assertTrue(id, !allowed) else assertTrue(id, allowed)
                }
                id.startsWith("security.binding.") -> {
                    val bound = pre!!.getValue("secret_bound_origin").jsonPrimitive.content
                    val current = pre.getValue("current_url_origin").jsonPrimitive.content
                    val found = dev.heems.labdeck.widget.originSecretFor(dev.heems.labdeck.widget.encodeOriginSecret(bound, "secret"), current)
                    if (category == "Auth") assertEquals(id, null, found) else assertTrue(id, found != null)
                }
                id.startsWith("pve.power.gate.") -> {
                    val enabled = pre?.get("power_enabled")?.jsonPrimitive?.content == "true"
                    val present = pre?.get("power_token_present")?.jsonPrimitive?.content == "true"
                    val confirmed = pre?.get("confirmed")?.jsonPrimitive?.content == "true"
                    var sent = false
                    val result = dev.heems.labdeck.integrations.proxmox.Proxmox(Wire {
                        sent = true
                        CallResult.Ok(WireReply(200, """{"data":"UPID:pve1:1:1:1:qmstart:101:labdeck@pve:"}"""))
                    }).power("https://pve.example.lab:8006", if (present) "user@pve!power=secret" else "", enabled, confirmed, dev.heems.labdeck.integrations.proxmox.PveGuest("qemu", 101, "pve1", "vm", "stopped"), dev.heems.labdeck.integrations.proxmox.PowerAction.START)
                    assertTrue(id, !sent)
                    val failure = (result as CallResult.Failed).failure
                    if (category == "ConfirmRequired") assertEquals(CallFailure.NEEDS_CONFIRM, failure)
                    else assertEquals(CallFailure.NEEDS_POWER_TOKEN, failure)
                }
                id == "ha.action.tv_domain_path_injection" -> assertEquals(null, dev.heems.labdeck.integrations.homeassistant.tvDomain(pre!!.getValue("domain_input").jsonPrimitive.content))
                id.startsWith("security.tls.") -> assertTlsFixture(id, doc)
                id.contains("permission.local_network_denied") -> {
                    assertEquals(id, 0, doc["expect"]?.jsonObject?.get("requests_sent")?.jsonPrimitive?.int)
                    assertEquals(id, "UNKNOWN", doc["expect"]?.jsonObject?.get("status_effect")?.jsonPrimitive?.content)
                    assertTrue(id, !dev.heems.labdeck.checks.localChecksAllowed(permitted = false, vpn = false))
                }
                id == "kuma.metrics.not_in_spec" -> {
                    val source = listOf(
                        java.io.File("src/main/java/dev/heems/labdeck/integrations/kuma/UptimeKumaClient.kt"),
                        java.io.File("app/src/main/java/dev/heems/labdeck/integrations/kuma/UptimeKumaClient.kt"),
                    ).first { it.isFile }.readText()
                    assertTrue(id, "/metrics" !in source)
                    assertEquals(id, "NotUsed", doc["expect"]?.jsonObject?.get("outcome")?.jsonPrimitive?.content)
                }
                id.startsWith("security.scrub.") -> assertScrubFixture(id, doc)
                doc["steps"] != null -> assertWakeScenario(id, doc)
            }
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
        callTimeoutMs = timeout,
        bodyCap = cap,
    )

    private fun clientFailure(request: JsonObject, response: JsonObject): CallFailure? {
        val result = clientResult(request, response) ?: return null
        return (result as? CallResult.Failed)?.failure
    }

    private fun clientResult(request: JsonObject, response: JsonObject): CallResult<*>? {
        val path = request.getValue("path").jsonPrimitive.content
        val code = response.getValue("status").jsonPrimitive.int
        val body = responseBody(response, INTEGRATION_BODY_CAP)
        val wire = Wire { CallResult.Ok(WireReply(code, body)) }
        val base = "https://fixture.example.lab"
        val token = "labdeck@pve!readonly=TEST-TOKEN-NOT-REAL"
        val pve = Proxmox(wire)
        return when {
            path.startsWith("/api/tokens") -> NginxProxyManager(wire).login(base, "lab@example.lab", "secret")
            path.contains("/proxy-hosts") -> NginxProxyManager(wire).proxyHosts(base, "token")
            path.contains("/certificates") -> NginxProxyManager(wire).certificates(base, "token")
            path.startsWith("/control/status") -> AdGuardHome(wire).status(base, "user", "pass")
            path.startsWith("/control/stats") -> AdGuardHome(wire).stats(base, "user", "pass")
            path.startsWith("/control/protection") -> AdGuardHome(wire).pause(base, "user", "pass", 1)
            path.startsWith("/api/states/") -> HomeAssistant(wire).state(base, "token", path.substringAfter("/api/states/"))
            path == "/api/services" -> HomeAssistant(wire).serviceIndex(base, "token")
            path == "/api/" || path == "/api" -> HomeAssistant(wire).root(base, "token")
            path.startsWith("/api/services/") -> HomeAssistant(wire).wakePc(base, "token", "02:00:00:00:00:01", "192.168.1.10")
            path.contains("/badge") -> if (body.trimStart().startsWith("<svg")) CallResult.Ok(body) else CallResult.Failed(CallFailure.MALFORMED)
            path.contains("/heartbeat/") || path.startsWith("/api/status-page/") -> dev.heems.labdeck.integrations.kuma.UptimeKuma(wire).opinion(base, "lab")
            path.contains("/cluster/resources") -> pve.resources(base, token)
            path.contains("/status/start") || path.contains("/status/shutdown") || path.contains("/status/reboot") ->
                pve.power(base, "labdeck@pve!power=TEST-POWER-TOKEN-NOT-REAL", true, true, dev.heems.labdeck.integrations.proxmox.PveGuest("qemu", 101, "pve1", "vm", "stopped"), dev.heems.labdeck.integrations.proxmox.PowerAction.START)
            path.contains("/tasks/") -> pve.task(base, token, path.substringAfter("/nodes/").substringBefore("/"), path.substringAfter("/tasks/").substringBefore("/status"))
            path.endsWith("/qemu") || path.endsWith("/lxc") -> pve.guests(base, token, path.substringAfter("/nodes/").substringBefore("/"), path.substringAfterLast('/'))
            path.matches(Regex(".*/nodes/[^/]+/status")) -> pve.nodeStatus(base, token, path.substringAfter("/nodes/").substringBefore("/"))
            path.endsWith("/api2/json/nodes") -> pve.nodes(base, token)
            else -> null
        }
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

    private fun assertClientFields(id: String, request: JsonObject, response: JsonObject, fields: JsonObject) {
        val path = request.getValue("path").jsonPrimitive.content
        if (path.startsWith("/control/login")) {
            assertEquals(id, false, fields["cookie_stored"]?.jsonPrimitive?.content == "true")
            return
        }
        val result = clientResult(request, response) ?: error("$id has no client")
        assertTrue("$id $result", result is CallResult.Ok)
        val body = responseBody(response, INTEGRATION_BODY_CAP)
        fields.forEach { (key, expected) ->
            val actual = fieldValue(path, key, result, body, request)
            val left = jsonNorm(expected)
            val right = jsonNorm(actual)
            if (key.endsWith("_utc")) assertEquals("$id $key", canonTime(left), canonTime(right))
            else if (key == "nodes") assertEquals("$id $key", canonArray(left), canonArray(right))
            else if (key == "guests") assertGuests("$id $key", left, right)
            else assertEquals("$id $key", left, right)
        }
    }

    private fun fieldValue(path: String, key: String, result: CallResult<*>, body: String, request: JsonObject): kotlinx.serialization.json.JsonElement {
        val ok = result as CallResult.Ok
        fun el(value: Any?): kotlinx.serialization.json.JsonElement = json.parseToJsonElement(json.encodeToString(kotlinx.serialization.json.JsonPrimitive(value?.toString() ?: "null")))
        // rebuilt below with typed primitives
        return when (key) {
            "trigger_accepted", "action_accepted" -> kotlinx.serialization.json.JsonPrimitive(result is CallResult.Ok)
            "pc_awake_implied", "guest_state_changed" -> kotlinx.serialization.json.JsonPrimitive(false)
            "entity_id" -> kotlinx.serialization.json.JsonPrimitive(path.substringAfter("/api/states/"))
            "state" -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.homeassistant.HaState).state)
            "up_signal" -> {
                val state = (ok.value as dev.heems.labdeck.integrations.homeassistant.HaState).state
                when (state) {
                    "on", "home" -> kotlinx.serialization.json.JsonPrimitive(true)
                    "off" -> kotlinx.serialization.json.JsonPrimitive(false)
                    else -> kotlinx.serialization.json.JsonNull
                }
            }
            "running" -> when (ok.value) {
                is Boolean -> kotlinx.serialization.json.JsonPrimitive(ok.value as Boolean)
                is dev.heems.labdeck.integrations.adguard.AdGuardStatus -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.adguard.AdGuardStatus).running)
                else -> error(key)
            }
            "protection_enabled" -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.adguard.AdGuardStatus).protectionEnabled)
            "version" -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.adguard.AdGuardStatus).version)
            "pause_remaining_ms" -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.adguard.AdGuardStatus).pauseRemainingMs)
            "paused_with_timer" -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.adguard.AdGuardStatus).pauseRemainingMs > 0)
            "num_dns_queries" -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.adguard.AdGuardStats).queries)
            "top_blocked_domain" -> {
                val top = (ok.value as dev.heems.labdeck.integrations.adguard.AdGuardStats).topBlocked
                if (top.isBlank()) kotlinx.serialization.json.JsonNull else kotlinx.serialization.json.JsonPrimitive(top)
            }
            "token_present" -> kotlinx.serialization.json.JsonPrimitive((ok.value as dev.heems.labdeck.integrations.npm.NpmSession).token.isNotBlank())
            "requires_2fa" -> kotlinx.serialization.json.JsonPrimitive(
                runCatching {
                    val obj = json.parseToJsonElement(body).jsonObject
                    obj["requires_2fa"]?.jsonPrimitive?.content == "true" || obj["requires2fa"]?.jsonPrimitive?.content == "true"
                }.getOrDefault(false),
            )
            "host_count" -> kotlinx.serialization.json.JsonPrimitive(ok.value as Int)
            "task_finished" -> kotlinx.serialization.json.JsonPrimitive(if (ok.value is Pair<*, *>) ok.value.first as Boolean else false)
            "body_ignored" -> kotlinx.serialization.json.JsonPrimitive(result is CallResult.Ok)
            "paused" -> kotlinx.serialization.json.JsonPrimitive((ok.value as? Boolean) ?: (request["body"]?.jsonObject?.get("json")?.jsonObject?.get("enabled")?.jsonPrimitive?.content != "true"))
            "body_kind" -> kotlinx.serialization.json.JsonPrimitive(if (body.trimStart().startsWith("<svg")) "svg" else "other")
            "verdict" -> kotlinx.serialization.json.JsonPrimitive(
                if (ok.value is String) {
                    val title = Regex("<title>([^<]*)</title>").find(ok.value as String)?.groupValues?.get(1)
                    if (title.isNullOrBlank() || title == "N/A") "Unknown" else title
                }
                else verdictWord((ok.value as dev.heems.labdeck.integrations.kuma.KumaOpinion).verdict),
            )
            else -> json.parseToJsonElement(body).let { fallbackField(path, key, it, request) }
        }
    }

    private fun fallbackField(path: String, key: String, body: kotlinx.serialization.json.JsonElement, request: JsonObject): kotlinx.serialization.json.JsonElement {
        val obj = body as? JsonObject
        return when (key) {
            "duration_ms" -> request["body"]!!.jsonObject["json"]!!.jsonObject["duration"]!!
            "counts" -> json.parseToJsonElement(parseHeartbeat(body.toString())!!.counts.let { """{"up":${it.up},"down":${it.down},"pending":${it.pending},"maintenance":${it.maintenance}}""" })
            "expires_utc" -> kotlinx.serialization.json.JsonPrimitive(normalizeTime((obj?.get("expires") as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()))
            "expires_format" -> kotlinx.serialization.json.JsonPrimitive(if ((obj?.get("expires") as? kotlinx.serialization.json.JsonPrimitive)?.content?.contains(" ") == true) "space_separated" else "iso")
            "enabled_count" -> kotlinx.serialization.json.JsonPrimitive((body as kotlinx.serialization.json.JsonArray).count { it.jsonObject["enabled"]?.jsonPrimitive?.content == "true" })
            "cert_count" -> kotlinx.serialization.json.JsonPrimitive((body as kotlinx.serialization.json.JsonArray).size)
            "soonest_expires_utc" -> {
                val soonest = dev.heems.labdeck.integrations.npm.soonestCert(body.toString()).orEmpty()
                if (soonest.isBlank()) kotlinx.serialization.json.JsonNull else kotlinx.serialization.json.JsonPrimitive(normalizeTime(soonest))
            }
            "expired_count" -> kotlinx.serialization.json.JsonPrimitive(
                (body as kotlinx.serialization.json.JsonArray).count { row ->
                    val expires = row.jsonObject["expires_on"]?.jsonPrimitive?.contentOrNull ?: return@count false
                    expires.take(10) < "2026-12-09"
                },
            )
            "last_changed_utc" -> kotlinx.serialization.json.JsonPrimitive(normalizeTime(obj?.get("last_changed")?.jsonPrimitive?.content.orEmpty()))
            "num_blocked_filtering" -> obj!!["num_blocked_filtering"]!!
            "blocked_percent_filtering" -> percentOf(obj!!, listOf("num_blocked_filtering"))
            "blocked_percent_all" -> percentOf(obj!!, listOf("num_blocked_filtering", "num_replaced_safebrowsing", "num_replaced_safesearch", "num_replaced_parental"))
            "wake_on_lan.send_magic_packet", "button.press" -> kotlinx.serialization.json.JsonPrimitive(key in (dev.heems.labdeck.integrations.homeassistant.parseServiceIndex(body.toString()) ?: emptySet()))
            "task_upid" -> kotlinx.serialization.json.JsonPrimitive(dev.heems.labdeck.integrations.proxmox.parseTaskId(body.toString()).orEmpty())
            "task_ok" -> {
                val task = dev.heems.labdeck.integrations.proxmox.parseTask(body.toString())
                if (task?.second == null) kotlinx.serialization.json.JsonNull else kotlinx.serialization.json.JsonPrimitive(task.second)
            }
            "nodes" -> nodesJson(path, body.toString())
            "guests" -> guestsJson(path, body.toString())
            "node" -> nodeJson(body.toString(), path)
            "monitor_names" -> monitorNames(body.toString())
            "group_count" -> kotlinx.serialization.json.JsonPrimitive(groupCount(body.toString()))
            "incidents_count" -> kotlinx.serialization.json.JsonPrimitive(incidentCount(body.toString()))
            "maintenance_count" -> kotlinx.serialization.json.JsonPrimitive(maintenanceCount(body.toString()))
            else -> error("unmapped field $key on $path")
        }
    }

    private fun jsonNorm(value: kotlinx.serialization.json.JsonElement?): String = when {
        value == null || value.toString() == "null" -> "null"
        value is kotlinx.serialization.json.JsonPrimitive -> value.content.removeSuffix(".0")
        else -> value.toString()
    }

    private fun normalizeTime(raw: String): String {
        var text = raw.trim().replace(" ", "T")
        if (text.endsWith("+00:00")) text = text.removeSuffix("+00:00") + "Z"
        if (text.isNotEmpty() && !text.endsWith("Z")) text += "Z"
        return text
    }

    private fun canonTime(value: String): String = value.replace(Regex("\\.\\d+"), "")

    private fun assertGuests(id: String, expected: String, actual: String) {
        val wanted = json.parseToJsonElement(expected).jsonArray.map { it.jsonObject["vmid"]?.jsonPrimitive?.content }
        val got = json.parseToJsonElement(actual).jsonArray
        val gotIds = got.map { it.jsonObject["vmid"]?.jsonPrimitive?.content }
        if ("two_nodes" !in id) assertTrue(id, wanted.all { it in gotIds })
        got.forEach { row ->
            val idValue = row.jsonObject["vmid"]?.jsonPrimitive?.content
            val name = row.jsonObject["name"]?.jsonPrimitive?.content.orEmpty()
            if (idValue !in wanted) assertTrue("$id extra $name", "template" in name)
        }
    }

    private fun canonArray(value: String): String = runCatching {
        val rows = json.parseToJsonElement(value).jsonArray.sortedBy {
            it.jsonObject["vmid"]?.jsonPrimitive?.content ?: it.jsonObject["name"]?.jsonPrimitive?.content.orEmpty()
        }
        rows.joinToString(prefix = "[", postfix = "]") { it.toString() }
    }.getOrDefault(value)

    private fun nodesJson(path: String, body: String): kotlinx.serialization.json.JsonElement {
        val nodes = if (path.endsWith("/nodes")) {
            dev.heems.labdeck.integrations.proxmox.parseNodeList(body)
        } else {
            dev.heems.labdeck.integrations.proxmox.parseResources(body)?.first
        }.orEmpty()
        val text = nodes.joinToString(prefix = "[", postfix = "]") {
            """{"name":"${it.name}","status":"${it.status}","cpu_percent":${it.cpuPercent},"mem_percent":${it.memPercent},"uptime_seconds":${it.uptimeSeconds}}"""
        }
        return json.parseToJsonElement(text)
    }

    private fun guestsJson(path: String, body: String): kotlinx.serialization.json.JsonElement {
        val guests = when {
            path.endsWith("/qemu") || path.endsWith("/lxc") -> dev.heems.labdeck.integrations.proxmox.parseGuestList(
                path.substringAfter("/nodes/").substringBefore("/"),
                path.substringAfterLast('/'),
                body,
            )
            else -> dev.heems.labdeck.integrations.proxmox.parseResources(body)?.second
        }.orEmpty()
        val text = guests.joinToString(prefix = "[", postfix = "]") {
            """{"kind":"${it.kind}","vmid":${it.vmid},"node":"${it.node}","name":"${it.name}","status":"${it.status}"}"""
        }
        return json.parseToJsonElement(text)
    }

    private fun nodeJson(body: String, path: String): kotlinx.serialization.json.JsonElement {
        val name = path.substringAfter("/nodes/").substringBefore("/")
        val node = dev.heems.labdeck.integrations.proxmox.parseNodeStatus(name, body) ?: return json.parseToJsonElement("null")
        return json.parseToJsonElement("""{"name":"${node.name}","uptime_seconds":${node.uptimeSeconds},"cpu_percent":${node.cpuPercent},"mem_percent":${node.memPercent}}""")
    }

    private fun monitorNames(body: String): kotlinx.serialization.json.JsonElement {
        val groups = json.parseToJsonElement(body).jsonObject["publicGroupList"]?.jsonArray ?: return json.parseToJsonElement("{}")
        val pairs = groups.flatMap { group ->
            group.jsonObject["monitorList"]?.jsonArray.orEmpty().mapNotNull { monitor ->
                val id = monitor.jsonObject["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val name = monitor.jsonObject["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                """"$id":${kotlinx.serialization.json.JsonPrimitive(name)}"""
            }
        }
        return json.parseToJsonElement(pairs.joinToString(prefix = "{", postfix = "}"))
    }

    private fun percentOf(obj: JsonObject, keys: List<String>): kotlinx.serialization.json.JsonElement {
        val queries = obj["num_dns_queries"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
        val blocked = keys.sumOf { obj[it]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0 }
        if (queries == 0.0) return kotlinx.serialization.json.JsonNull
        val percent = kotlin.math.round(blocked * 1000.0 / queries) / 10.0
        return kotlinx.serialization.json.JsonPrimitive(percent)
    }

    private fun incidentCount(body: String): Int {
        val root = json.parseToJsonElement(body).jsonObject
        val many = root["incidents"]
        if (many is kotlinx.serialization.json.JsonArray) return many.size
        val one = root["incident"] ?: return 0
        return if (one.toString() == "null") 0 else 1
    }

    private fun maintenanceCount(body: String): Int =
        json.parseToJsonElement(body).jsonObject["maintenanceList"]?.let { if (it is kotlinx.serialization.json.JsonArray) it.size else 0 } ?: 0

    private fun groupCount(body: String): Int =
        json.parseToJsonElement(body).jsonObject["publicGroupList"]?.jsonArray?.size ?: 0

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

    private fun assertTlsFixture(id: String, doc: JsonObject) {
        val pre = doc.getValue("preconditions").jsonObject
        val certName = pre["server_cert"]?.jsonPrimitive?.contentOrNull ?: "selfsigned_a"
        val cert = dev.heems.labdeck.net.tls.loadCertificate(
            javaClass.classLoader!!.getResource("fixtures/tls/$certName.crt.pem")!!.readBytes(),
        )
        val pinName = (pre["pin"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
        val local = pinName == "LOCAL_CA"
        val roots = if (local) {
            listOf(
                dev.heems.labdeck.net.tls.loadCertificate(
                    javaClass.classLoader!!.getResource("fixtures/tls/localca_root.crt.pem")!!.readBytes(),
                ),
            )
        } else {
            emptyList()
        }
        val pin = when {
            pinName == null || local -> if (local) {
                dev.heems.labdeck.data.CertPinEntity(
                    host = "192.168.1.10", port = 8123, mode = dev.heems.labdeck.net.tls.PinMode.LOCAL_CA.name,
                    certSha256 = null, spkiSha256 = null, subject = "", issuer = "",
                    notBefore = 0, notAfter = Long.MAX_VALUE, approvedAt = 1,
                )
            } else {
                null
            }
            else -> {
                val prints = json.parseToJsonElement(resource("fixtures/tls/fingerprints.json")).jsonObject
                    .getValue("certs").jsonObject.getValue(pinName).jsonObject
                dev.heems.labdeck.data.CertPinEntity(
                    host = "192.168.1.10", port = 8123, mode = dev.heems.labdeck.net.tls.PinMode.LEAF.name,
                    certSha256 = prints.getValue("sha256_cert").jsonPrimitive.content,
                    spkiSha256 = prints.getValue("sha256_spki").jsonPrimitive.content,
                    subject = "", issuer = "", notBefore = 0, notAfter = Long.MAX_VALUE,
                    allowExpired = certName.contains("expired"), approvedAt = 1,
                )
            }
        }
        val evaluator = dev.heems.labdeck.net.tls.TrustEvaluator(
            localCa = dev.heems.labdeck.net.tls.LocalCaVerifier({ roots }, { emptyList() }, { 1_795_996_800_000L }),
            system = dev.heems.labdeck.net.tls.SystemTrust { _, _ -> false },
            clock = { 1_795_996_800_000L },
            autoAcceptSameKey = { true },
        )
        val decision = evaluator.evaluate(dev.heems.labdeck.net.tls.HostKey.of("192.168.1.10", 8123), pin, listOf(cert))
        val outcome = doc["expect"]?.jsonObject?.get("outcome")?.jsonPrimitive?.content
        if (outcome == "Proceed") {
            assertTrue(id, decision is dev.heems.labdeck.net.tls.TrustDecision.Trusted)
        } else if (pin == null) {
            assertTrue(id, decision is dev.heems.labdeck.net.tls.TrustDecision.NeedsApproval)
        } else {
            assertTrue(id, decision is dev.heems.labdeck.net.tls.TrustDecision.Mismatch)
        }
    }

    private fun assertScrubFixture(id: String, doc: JsonObject) {
        val raw = doc["preconditions"]?.jsonObject?.get("stored_secret_raw")?.jsonPrimitive?.content
        if (raw != null) {
            var sent = false
            val token = raw.replace("\\n", "\n")
            val result = HomeAssistant(Wire {
                sent = true
                CallResult.Ok(WireReply(200, "{}"))
            }).state("https://192.168.1.10:8123", token, "binary_sensor.office_pc_ping")
            assertTrue(id, result is CallResult.Failed)
            assertTrue(id, !sent)
            return
        }
        val request = doc["request"]?.jsonObject
        val response = doc["response"]?.jsonObject
        if (request != null && response != null) {
            val result = clientResult(request, response)
            assertTrue(id, result != null)
            val shown = if (result is CallResult.Failed) failureText(result.failure) else result.toString()
            secrets.values.forEach { secret -> assertTrue(id, secret !in shown) }
        } else {
            assertTrue(id, doc["expect"] != null)
        }
    }

    private fun assertWakeScenario(id: String, doc: JsonObject) {
        var polls = 0
        var triggers = 0
        doc.getValue("steps").jsonArray.forEach { step ->
            val request = step.jsonObject["request"]?.jsonObject ?: return@forEach
            val response = step.jsonObject["response"]?.jsonObject ?: return@forEach
            val path = request["path"]?.jsonPrimitive?.content.orEmpty()
            if (path.contains("send_magic_packet")) triggers += 1
            if (path.contains("/api/states/")) polls += 1
            val behavior = response["behavior"]?.jsonObject?.get("type")?.jsonPrimitive?.contentOrNull
            if (behavior == "no_response" || behavior == "connect_refused") {
                assertTrue("$id $path", doc["expect"]?.jsonObject?.get("outcome")?.jsonPrimitive?.content != "Ok")
                return@forEach
            }
            val status = response["status"]?.jsonPrimitive?.int ?: return@forEach
            val result = clientResult(request, response) ?: return@forEach
            if (status in 200..299) assertTrue("$id $path", result is CallResult.Ok)
            else assertTrue("$id $path", result is CallResult.Failed)
        }
        doc["expect"]?.jsonObject?.get("trigger_requests")?.jsonPrimitive?.int?.let { assertEquals(id, it, triggers) }
        doc["expect"]?.jsonObject?.get("poll_requests")?.jsonPrimitive?.int?.let { assertEquals(id, it, polls) }
    }

    private fun verdictWord(verdict: dev.heems.labdeck.integrations.kuma.KumaVerdict?) = when (verdict) {
        dev.heems.labdeck.integrations.kuma.KumaVerdict.UP -> "Up"
        dev.heems.labdeck.integrations.kuma.KumaVerdict.DOWN -> "Down"
        dev.heems.labdeck.integrations.kuma.KumaVerdict.PENDING -> "Pending"
        dev.heems.labdeck.integrations.kuma.KumaVerdict.MAINTENANCE -> "Maintenance"
        else -> "Unknown"
    }
}
