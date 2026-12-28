package dev.heems.labdeck.crash

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrashVectorTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun scrubberMatchesThePublishedVectors() {
        val root = json.parseToJsonElement(javaClass.getResource("/fixtures/phase7/sentry-scrub-vectors.json")!!.readText()).jsonObject
        root.getValue("vectors").jsonArray.forEach { element ->
            val vector = element.jsonObject
            val id = vector.getValue("id").jsonPrimitive.content
            val consent = vector.getValue("consentAtMillis").jsonPrimitive.content.toLong()
            val actual = CrashScrubber { consent }.scrubJson(vector.getValue("input").jsonObject.toString())
            val expected = vector["expected"]
            if (expected == null || expected is JsonPrimitive && expected.content == "null") {
                assertNull(id, actual)
            } else {
                assertEquals(id, canonical(expected), canonical(json.parseToJsonElement(actual!!)))
            }
        }
    }

    @Test
    fun dsnAcceptsOnlyUsIngestHttps() {
        val good = "https://0123456789abcdef0123456789abcdef@o123.ingest.us.sentry.io/456"
        assertEquals("o123.ingest.us.sentry.io", CrashEgress.parseDsn(good)?.host)
        assertNull(CrashEgress.parseDsn("http://0123456789abcdef0123456789abcdef@o123.ingest.us.sentry.io/456"))
        assertNull(CrashEgress.parseDsn("https://0123456789abcdef0123456789abcdef@o123.ingest.sentry.io/456"))
    }

    @Test
    fun dsnAcceptsSixteenDigitOrgAndProjectIds() {
        val publicKey = "0123456789abcdef0123456789abcdef"
        val sixteen = "https://$publicKey@o1234567890123456.ingest.us.sentry.io/9876543210987654"
        assertEquals("o1234567890123456.ingest.us.sentry.io", CrashEgress.parseDsn(sixteen)?.host)
        assertEquals("9876543210987654", CrashEgress.parseDsn(sixteen)?.projectId)

        val twenty = "https://$publicKey@o12345678901234567890.ingest.us.sentry.io/09876543210987654321"
        assertEquals("o12345678901234567890.ingest.us.sentry.io", CrashEgress.parseDsn(twenty)?.host)
        assertEquals("09876543210987654321", CrashEgress.parseDsn(twenty)?.projectId)

        assertNull(CrashEgress.parseDsn("https://$publicKey@o123456789012345678901.ingest.us.sentry.io/9876543210987654"))
        assertNull(CrashEgress.parseDsn("https://$publicKey@o1234567890123456.ingest.us.sentry.io/987654321098765432109"))
        assertNull(CrashEgress.parseDsn("https://$publicKey@o1234567890123456.ingest.sentry.io/9876543210987654"))
        assertNull(CrashEgress.parseDsn("https://$publicKey@o1234567890123456.ingest.de.sentry.io/9876543210987654"))
    }

    private fun canonical(value: JsonElement): String = when (value) {
        is JsonObject -> value.entries.sortedBy { it.key }.joinToString(",", "{", "}") { "${it.key}:${canonical(it.value)}" }
        is JsonArray -> value.joinToString(",", "[", "]") { canonical(it) }
        is JsonPrimitive -> value.content
        else -> "null"
    }
}
