package dev.heems.labdeck.checks

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertPostingTest {
    @Test
    fun vectorsDriveChannelsSilenceFlapAndRecoveryTimeout() {
        val root = JSONObject(javaClass.classLoader!!.getResource("phase4-vectors.json")!!.readText())
        val status = root.getJSONArray("statusVectors")
        val certs = root.getJSONArray("certVectors")
        assertEquals(60, root.getJSONArray("rollupVectors").length() + status.length() + certs.length() + root.getJSONArray("cycleVectors").length())
        for (index in 0 until status.length()) {
            val vector = status.getJSONObject(index)
            val input = vector.getJSONObject("input")
            val events = input.getJSONArray("events")
            val parsed = List(events.length()) { eventIndex ->
                val event = events.getJSONObject(eventIndex)
                event.keys().asSequence().associateWith { key -> if (event.isNull(key)) null else event.get(key) }
            }
            val config = mutableMapOf<String, Any?>("thresholdMs" to 1000, "zone" to "America/Los_Angeles")
            if (input.has("config")) {
                val extra = input.getJSONObject("config")
                extra.keys().forEach { key ->
                    val value = extra.get(key)
                    config[key] = when {
                        extra.isNull(key) -> null
                        value is JSONObject -> value.keys().asSequence().associateWith { value.getString(it) }
                        else -> value
                    }
                }
            }
            val steps = runStatus(parsed, config)
            val expected = vector.getJSONObject("expected").getJSONArray("steps")
            val posted = mutableListOf<PlannedAlert>()
            for (step in 0 until expected.length()) {
                val row = expected.getJSONObject(step)
                val note = steps[step].second
                if (row.isNull("notify")) {
                    assertNull(vector.getString("id"), note)
                } else {
                    val notify = row.getJSONObject("notify")
                    val plan = planStatusAlert("svc", "nas", note!!)
                    posted += plan
                    assertEquals(notify.getBoolean("silent"), plan.silent)
                    assertTrue(plan.tag == "target:svc")
                    when (notify.getString("kind")) {
                        "RECOVERED" -> {
                            assertEquals("status_recovered", plan.channelId)
                            assertEquals(RECOVERED_TIMEOUT_MS, plan.timeoutAfterMs)
                        }
                        "FLAPPING" -> {
                            assertEquals("status_down", plan.channelId)
                            assertTrue(plan.ongoing)
                            assertNull(plan.timeoutAfterMs)
                        }
                        else -> {
                            assertEquals("status_down", plan.channelId)
                            assertNull(plan.timeoutAfterMs)
                        }
                    }
                }
            }
            assertEquals(vector.getString("id"), steps.count { it.second != null }, posted.size)
        }
        for (index in 0 until certs.length()) {
            val vector = certs.getJSONObject(index)
            val input = vector.getJSONObject("input")
            val last = if (input.has("lastNotified")) input.getJSONObject("lastNotified") else null
            val quiet = if (input.has("quietHours")) input.getJSONObject("quietHours") else null
            val result = certAlert(
                input.getString("now"),
                input.getString("notAfter"),
                input.optString("zone", "America/Los_Angeles"),
                last?.optString("localDate"),
                last?.optString("level"),
                if (quiet == null) null else mapOf("start" to quiet.getString("start"), "end" to quiet.getString("end")),
            )
            val expected = vector.getJSONObject("expected")
            if (!expected.getBoolean("notify")) {
                assertEquals(vector.getString("id"), false, result.second)
            } else {
                val plan = planCertAlert("nas.example.lab", result.first, result.third == true)
                assertEquals("cert_expiry", plan.channelId)
                assertEquals("cert:nas.example.lab", plan.tag)
                if (expected.has("silent")) assertEquals(expected.getBoolean("silent"), plan.silent) else assertEquals(false, plan.silent)
            }
        }
    }

    @Test
    fun twoAlertsCollapseToOneSummaryAndSilentOnesStay() {
        val alerts = listOf(
            planStatusAlert("a", "nas", AlertNote("DOWN", silent = true)),
            planStatusAlert("b", "plex", AlertNote("RECOVERED", silent = true)),
        )
        val cycle = finishCycle(alerts, listOf("DOWN", "RECOVERED"))
        assertEquals(3, cycle.size)
        assertTrue(cycle.all { it.silent })
        assertEquals("summary", cycle.last().tag)
        assertEquals(STATUS_GROUP, cycle.last().group)
        assertTrue(cycle.last().summary)
    }
}
