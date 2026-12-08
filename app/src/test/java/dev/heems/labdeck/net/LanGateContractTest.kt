package dev.heems.labdeck.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address
import java.net.UnknownHostException

class LanGateContractTest {
    private val root = Json.parseToJsonElement(
        checkNotNull(javaClass.classLoader.getResource("langate-vectors.json")).readText(),
    ).jsonObject

    @Test
    fun fileCountsMatchTheHeader() {
        assertEquals("2.1", root.getValue("version").jsonPrimitive.content)
        val gates = root.array("vectors").size
        val configs = root.array("configVectors").size
        val normalizations = root.array("normalizationVectors").size
        assertEquals(gates, root.int("gateVectorCount"))
        assertEquals(configs, root.int("configVectorCount"))
        assertEquals(normalizations, root.int("normalizationVectorCount"))
        assertEquals(gates + configs + normalizations, root.int("vectorCount"))
    }

    @Test
    fun ttlSequenceIsOneGateWithAChangingResolver() {
        val steps = root.array("vectors").map { it.jsonObject }
            .filter { it["sequence"] != null }
            .sortedBy { it.obj("sequence").getValue("step").jsonPrimitive.content.toInt() }
        assertEquals(listOf(1, 2, 3), steps.map { it.obj("sequence").getValue("step").jsonPrimitive.content.toInt() })
        var cursor = 0
        val gate = LanGate(
            resolver = HostResolver {
                val ips = steps[cursor].obj("input").array("resolvedIps").map { it.jsonPrimitive.content }
                cursor += 1
                ips
            },
        )
        steps.forEach { step ->
            val decision = gate.decide(step.obj("input").getValue("host").jsonPrimitive.content)
            val expected = step.obj("expected")
            assertEquals(expected.getValue("verdict").jsonPrimitive.content == "ALLOW", decision.allowed)
            assertEquals(expected.getValue("reasonCode").jsonPrimitive.content, decision.reasonCode.name)
            expected["connectIps"]?.jsonArray?.let { ips ->
                assertEquals(ips.map { it.jsonPrimitive.content }, decision.connectIps)
            }
        }
        assertEquals(steps.size, cursor)
    }
}

class LanLiteralAddressTest {
    @Test
    fun httpLiteralReachesLanDns() {
        val gate = LanGate()
        val decision = gate.decide("https://192.168.1.1/")
        assertTrue(decision.allowed)
        assertEquals("192.168.1.1", decision.addresses.single().hostAddress)
        val lookedUp = LanDns(gate).lookup("192.168.1.1")
        assertEquals("192.168.1.1", lookedUp.single().hostAddress)
    }

    @Test
    fun ulaAndMappedLiteralsKeepAnAddress() {
        val gate = LanGate()
        val ula = gate.decide("fd00::10")
        assertTrue(ula.allowed)
        assertEquals(16, ula.addresses.single().address.size)
        assertEquals("fd00::10", ula.host)
        val mapped = gate.decide("::ffff:192.168.1.1")
        assertTrue(mapped.allowed)
        assertTrue(mapped.addresses.single() is Inet4Address)
        assertEquals("192.168.1.1", mapped.addresses.single().hostAddress)
        assertEquals(listOf("192.168.1.1"), LanDns(gate).lookup("::ffff:c0a8:101").map { it.hostAddress })
    }

    @Test
    fun blockedLiteralIsLoggedAndNotConnected() {
        val logged = mutableListOf<String>()
        val dns = LanDns(LanGate()) { host, _, reason, _ -> logged += "$host $reason" }
        assertThrows(UnknownHostException::class.java) { dns.lookup("8.8.8.8") }
        assertEquals(listOf("8.8.8.8 BLOCKED_NOT_PRIVATE"), logged)
    }
}

private fun JsonObject.obj(name: String) = getValue(name).jsonObject
private fun JsonObject.array(name: String) = getValue(name).jsonArray
private fun JsonObject.int(name: String) = getValue(name).jsonPrimitive.content.toInt()
