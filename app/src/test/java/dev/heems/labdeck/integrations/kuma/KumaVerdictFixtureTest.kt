package dev.heems.labdeck.integrations.kuma

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KumaVerdictFixtureTest {
    @Test
    fun heartbeatVerdictEnumFixtures() {
        val names = listOf(
            "kuma.heartbeat.pending_only.json",
            "kuma.heartbeat.up_and_pending.json",
            "kuma.heartbeat.maintenance_only.json",
            "kuma.heartbeat.up_and_maintenance.json",
            "kuma.heartbeat.down_and_maintenance.json",
            "kuma.heartbeat.pending_then_down.json",
        )
        names.forEach { name ->
            val root = Json.parseToJsonElement(
                javaClass.classLoader!!.getResource("fixtures/phase6/uptime-kuma/$name")!!.readText(),
            ).jsonObject
            val body = root.getValue("response").jsonObject.getValue("body_json").toString()
            val reading = parseHeartbeat(body)!!
            val fields = root.getValue("expect").jsonObject.getValue("fields").jsonObject
            assertEquals(name, fields.getValue("verdict").jsonPrimitive.content, verdictName(reading.verdict))
            val counts = fields.getValue("counts").jsonObject
            assertEquals(name, counts.getValue("up").jsonPrimitive.int, reading.counts.up)
            assertEquals(name, counts.getValue("down").jsonPrimitive.int, reading.counts.down)
            assertEquals(name, counts.getValue("pending").jsonPrimitive.int, reading.counts.pending)
            assertEquals(name, counts.getValue("maintenance").jsonPrimitive.int, reading.counts.maintenance)
        }
        assertFalse(KumaStatusMap.countsTowardDown(KumaVerdict.PENDING))
        assertFalse(KumaStatusMap.countsTowardDown(KumaVerdict.MAINTENANCE))
        assertFalse(KumaStatusMap.raisesAlert(KumaVerdict.PENDING))
        assertFalse(KumaStatusMap.raisesAlert(KumaVerdict.MAINTENANCE))
        assertEquals("checking", KumaStatusMap.badgeWord(KumaVerdict.PENDING))
        assertEquals("planned", KumaStatusMap.badgeWord(KumaVerdict.MAINTENANCE))
    }

    private fun verdictName(verdict: KumaVerdict) = when (verdict) {
        KumaVerdict.UP -> "Up"
        KumaVerdict.DOWN -> "Down"
        KumaVerdict.PENDING -> "Pending"
        KumaVerdict.MAINTENANCE -> "Maintenance"
        KumaVerdict.UNKNOWN -> "Unknown"
    }
}
