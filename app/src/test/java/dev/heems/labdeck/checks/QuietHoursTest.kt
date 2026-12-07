package dev.heems.labdeck.checks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {
    @Test
    fun invalidClocksDoNotThrow() {
        listOf("7:00", "25:61", "abc", "22:", "10pm", "2").forEach { bad ->
            val result = runCatching {
                advanceAlert(
                    AlertState(status = "DOWN", fails = 2, alertOpen = true, downSince = 1, firstFailAt = 1),
                    mapOf("t" to "2026-12-01T06:20:00Z", "check" to "OK", "latencyMs" to 10),
                    mapOf(
                        "thresholdMs" to 1000,
                        "zone" to "America/Los_Angeles",
                        "quietHours" to mapOf("start" to bad, "end" to "07:00"),
                    ),
                )
            }
            assertTrue(bad, result.isSuccess)
        }
    }

    @Test
    fun validRangeStaysSilentAndGarbageIsIgnored() {
        assertEquals(22 * 60, parseQuietClock("22:00"))
        assertEquals(7 * 60, parseQuietClock("7:00"))
        assertEquals(22 * 60, quietMinutes(22 * 60))
        assertNull(parseQuietClock("25:61"))
        assertNull(parseQuietClock("abc"))
        assertNull(parseQuietClock("10pm"))
        val note = advanceAlert(
            AlertState(status = "UP", fails = 1, firstFailAt = 1),
            mapOf("t" to "2026-12-01T06:20:00Z", "check" to "FAIL"),
            mapOf(
                "thresholdMs" to 1000,
                "zone" to "America/Los_Angeles",
                "quietHours" to mapOf("start" to "22:00", "end" to "07:00"),
            ),
        )
        assertEquals("DOWN", note?.kind)
        assertEquals(true, note?.silent)
        val ignored = advanceAlert(
            AlertState(status = "UP", fails = 1, firstFailAt = 1),
            mapOf("t" to "2026-12-01T06:20:00Z", "check" to "FAIL"),
            mapOf(
                "thresholdMs" to 1000,
                "zone" to "America/Los_Angeles",
                "quietHours" to mapOf("start" to "abc", "end" to "nope"),
            ),
        )
        assertEquals(false, ignored?.silent)
    }

    @Test
    fun equalStartAndEndAreOff() {
        val note = advanceAlert(
            AlertState(status = "UP", fails = 1, firstFailAt = 1),
            mapOf("t" to "2026-12-01T06:20:00Z", "check" to "FAIL"),
            mapOf(
                "thresholdMs" to 1000,
                "zone" to "America/Los_Angeles",
                "quietHours" to mapOf("start" to "22:00", "end" to "22:00"),
            ),
        )
        assertEquals("DOWN", note?.kind)
        assertEquals(false, note?.silent)
    }
}
