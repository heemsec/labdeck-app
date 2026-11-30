package dev.heems.labdeck.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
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
        val result = GateEval.evaluate(request(input), policy(root.obj("defaultConfig"), input.objOrNull("config")))
        assertEquals(expected.str("verdict"), result.verdict.name)
        assertEquals(expected.str("reasonCode"), result.reasonCode.name)
        expected.boolOrNull("resolveCalled")?.let { assertEquals(it, result.resolveCalled) }
        expected.arrayOrNull("connectIps")?.let { ips ->
            assertEquals(ips.map { it.jsonPrimitive.content }, result.connectIps)
        }
        expected.strOrNull("canonicalHost")?.let { assertEquals(it, result.canonicalHost) }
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
            val gate = GateEval.evaluate(
                GateRequest(
                    raw = normalized,
                    isUrl = true,
                    resolvedIps = input.arrayOrNull("resolvedIps")?.map { it.jsonPrimitive.content } ?: emptyList(),
                ),
                policy(root.obj("defaultConfig"), null),
            )
            assertEquals(gateExpected.str("verdict"), gate.verdict.name)
            assertEquals(gateExpected.str("reasonCode"), gate.reasonCode.name)
        }
    }

    private fun vector(root: JsonObject, name: String): JsonObject =
        root.array(name).map { it.jsonObject }.first { it.str("id") == id }

    private fun request(input: JsonObject): GateRequest {
        val isUrl = input.containsKey("url")
        return GateRequest(
            raw = if (isUrl) input.str("url") else input.str("host"),
            isUrl = isUrl,
            resolvedIps = input.arrayOrNull("resolvedIps")?.map { it.jsonPrimitive.content } ?: emptyList(),
            resolveError = input.strOrNull("resolveError") != null,
            mode = if (input.strOrNull("mode") == "webviewPreflight") EvalMode.WEBVIEW_PREFLIGHT else EvalMode.DNS,
        )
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
