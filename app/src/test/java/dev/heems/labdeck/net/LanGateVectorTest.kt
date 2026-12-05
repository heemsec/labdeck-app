package dev.heems.labdeck.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class LanGateVectorTest(
    private val section: String,
    private val id: String,
) {
    @Test
    fun vector() {
        val root = vectors()
        when (section) {
            "gate" -> checkGate(root, vector(root, "vectors"))
            "config" -> checkConfig(vector(root, "configVectors"))
            "editor" -> checkEditor(root, vector(root, "normalizationVectors"))
        }
    }

    private fun checkGate(root: JsonObject, vector: JsonObject) {
        val input = vector.obj("input")
        val expected = vector.obj("expected")
        assertGate(
            raw = if (input.containsKey("url")) input.str("url") else input.str("host"),
            asUrl = input.containsKey("url"),
            policy = policy(root.obj("defaultConfig"), input.objOrNull("config")),
            resolvedIps = input.arrayOrNull("resolvedIps")?.map { it.jsonPrimitive.content } ?: emptyList(),
            resolveError = input.strOrNull("resolveError") != null,
            mode = if (input.strOrNull("mode") == "webviewPreflight") EvalMode.WEBVIEW_PREFLIGHT else EvalMode.DNS,
            expected = expected,
            dnsHost = dnsHost(input),
        )
    }

    private fun checkConfig(vector: JsonObject) {
        val input = vector.obj("input")
        val expected = vector.obj("expected")
        val actual = if (input.containsKey("suffix")) {
            LanConfig.suffix(input.str("suffix"))
        } else {
            LanConfig.vpnList(
                input.array("vpnCidrs").map { it.jsonPrimitive.content },
                confirmed = input.boolOrNull("userConfirmedPublic") ?: false,
            )
        }
        assertEquals(expected.str("result"), actual.result.name)
        expected.strOrNull("reasonCode")?.let { assertEquals(it, actual.reasonCode) }
        expected.intOrNull("index")?.let { assertEquals(it, actual.index) }
        when (val canonical = expected["canonical"]) {
            is kotlinx.serialization.json.JsonPrimitive -> assertEquals(canonical.content, actual.canonical)
            is JsonArray -> assertEquals(canonical.map { it.jsonPrimitive.content }, actual.canonicalList)
            null -> Unit
            else -> error("$id canonical")
        }
        expected.arrayOrNull("warnings")?.let { warnings ->
            if (warnings.firstOrNull() is JsonObject) {
                val want = warnings.map { it.jsonObject.int("index") to it.jsonObject.str("code") }
                assertEquals(want, actual.indexedWarnings.map { it.index to it.code })
            } else {
                assertEquals(warnings.map { it.jsonPrimitive.content }, actual.warnings)
            }
        }
    }

    private fun checkEditor(root: JsonObject, vector: JsonObject) {
        val input = vector.obj("input")
        val expected = vector.obj("expected")
        val actual = normalizeServiceUrl(input.str("raw"))
        assertEquals(expected.str("result"), actual.result.name)
        expected.strOrNull("reasonCode")?.let { assertEquals(it, actual.reasonCode) }
        val normalized = expected.strOrNull("normalized")
        if (normalized != null) {
            assertEquals(normalized, actual.normalized)
            val gateExpected = expected.obj("gate")
            assertGate(
                raw = normalized,
                asUrl = true,
                policy = policy(root.obj("defaultConfig"), null),
                resolvedIps = input.arrayOrNull("resolvedIps")?.map { it.jsonPrimitive.content } ?: emptyList(),
                resolveError = false,
                mode = EvalMode.DNS,
                expected = gateExpected,
                dnsHost = dnsHostFromUrl(normalized),
            )
        }
    }

    private fun assertGate(
        raw: String,
        asUrl: Boolean,
        policy: LanPolicy,
        resolvedIps: List<String>,
        resolveError: Boolean,
        mode: EvalMode,
        expected: JsonObject,
        dnsHost: String?,
    ) {
        val calls = AtomicInteger()
        val gate = LanGate(
            policy = { policy },
            resolver = HostResolver {
                calls.incrementAndGet()
                if (resolveError) throw UnknownHostException(it)
                resolvedIps
            },
        )
        val before = calls.get()
        val decision = gate.decide(raw, mode, asUrl = asUrl)
        assertEquals(expected.str("verdict") == "ALLOW", decision.allowed)
        assertEquals(expected.str("reasonCode"), decision.reasonCode.name)
        val resolveCalled = expected.boolOrNull("resolveCalled")
        resolveCalled?.let { assertEquals(it, calls.get() > before) }
        val beforeSyntax = calls.get()
        val syntax = gate.checkSyntax(raw, asUrl)
        assertEquals("checkSyntax must not resolve", beforeSyntax, calls.get())
        if (expected.str("verdict") == "BLOCK" && resolveCalled == false) {
            assertEquals(false, syntax.allowed)
            assertEquals(expected.str("reasonCode"), syntax.reasonCode.name)
        }
        expected.arrayOrNull("connectIps")?.let { ips ->
            assertEquals(ips.map { it.jsonPrimitive.content }, decision.connectIps)
        }
        expected.strOrNull("canonicalHost")?.let { assertEquals(it, decision.host) }
        if (mode == EvalMode.DNS) {
            val dns = LanDns(gate)
            if (!asUrl) {
                if (decision.allowed) {
                    assertDns(dns, raw, decision)
                } else {
                    assertThrows(UnknownHostException::class.java) { dns.lookup(raw) }
                }
            } else if (dnsHost != null && decision.allowed) {
                assertDns(dns, dnsHost, decision)
            } else if (dnsHost != null && !gate.decide(dnsHost).allowed) {
                assertThrows(UnknownHostException::class.java) { dns.lookup(dnsHost) }
            } else if (dnsHost != null) {
                dns.lookup(dnsHost)
            }
        }
    }

    private fun assertDns(dns: LanDns, host: String, decision: dev.heems.labdeck.net.GateDecision) {
        val lookedUp = dns.lookup(host)
        assertEquals(decision.connectIps.size, lookedUp.size)
        assertEquals(
            decision.addresses.map { it.address.toList() },
            lookedUp.map { it.address.toList() },
        )
    }

    private fun vector(root: JsonObject, name: String): JsonObject =
        root.array(name).map { it.jsonObject }.first { it.str("id") == id }

    private fun dnsHost(input: JsonObject): String? {
        input.strOrNull("host")?.let { return cleanHost(it) }
        return input.strOrNull("url")?.let(::dnsHostFromUrl)
    }

    private fun dnsHostFromUrl(url: String): String? {
        val trimmed = url.trim()
        if ("://" !in trimmed) return null
        val auth = trimmed.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        if (auth.isEmpty() || '@' in auth) return null
        return cleanHost(auth.substringBefore(':').let { if (auth.startsWith("[")) auth else it })
    }

    private fun cleanHost(raw: String): String? {
        var host = raw.trim()
        if (host.startsWith("[") && "]" in host) host = host.substring(1, host.indexOf(']'))
        host = host.substringBefore('%')
        if (host.isBlank() || host.any { it <= ' ' }) return null
        return host
    }

    private fun policy(defaults: JsonObject, override: JsonObject?): LanPolicy {
        val suffixes = (override?.arrayOrNull("suffixes") ?: defaults.array("suffixes")).map { it.jsonPrimitive.content }
        val cidrs = (override?.arrayOrNull("vpnCidrs") ?: defaults.array("vpnCidrs")).map { element ->
            checkNotNull(Cidr.parse(element.jsonPrimitive.content)) { "$id bad cidr" }
        }
        return LanPolicy(suffixes.toSet(), cidrs)
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        private fun vectors(): JsonObject = json.parseToJsonElement(
            checkNotNull(LanGateVectorTest::class.java.classLoader.getResource("langate-vectors.json")).readText(),
        ).jsonObject

        @JvmStatic
        @Parameterized.Parameters(name = "{0}/{1}")
        fun cases(): List<Array<String>> {
            val root = vectors()
            return listOf("vectors" to "gate", "configVectors" to "config", "normalizationVectors" to "editor")
                .flatMap { (key, section) ->
                    root.array(key).map { arrayOf(section, it.jsonObject.str("id")) }
                }
        }
    }
}

private fun JsonObject.obj(name: String) = getValue(name).jsonObject
private fun JsonObject.objOrNull(name: String) = get(name)?.jsonObject
private fun JsonObject.array(name: String) = getValue(name).jsonArray
private fun JsonObject.arrayOrNull(name: String) = get(name)?.jsonArray
private fun JsonObject.str(name: String) = getValue(name).jsonPrimitive.content
private fun JsonObject.strOrNull(name: String) = get(name)?.jsonPrimitive?.content
private fun JsonObject.boolOrNull(name: String) = get(name)?.jsonPrimitive?.boolean
private fun JsonObject.int(name: String) = getValue(name).jsonPrimitive.content.toInt()
private fun JsonObject.intOrNull(name: String) = get(name)?.jsonPrimitive?.content?.toInt()
