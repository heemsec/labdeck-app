package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CheckDailyEntity
import dev.heems.labdeck.data.CheckHourlyEntity
import dev.heems.labdeck.data.CheckSampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryViewTest {
    @Test
    fun windowsReadTheMatchingTier() {
        val now = 1_700_000_000_000L
        val samples = listOf(
            CheckSampleEntity(targetId = "s", ts = now - 3_600_000L, outcome = "OK", status = "UP", latencyMs = 20),
            CheckSampleEntity(targetId = "s", ts = now - 10L * 86_400_000L, outcome = "FAIL", status = "DOWN", latencyMs = null),
        )
        val hours = listOf(
            CheckHourlyEntity(targetId = "s", hourStart = now - 2L * 86_400_000L, nTotal = 4, nUp = 3, nSlow = 0, nDown = 1, nUnknown = 0, nFail = 1, latN = 3, latSum = 90, latMin = 10, latMax = 50),
            CheckHourlyEntity(targetId = "s", hourStart = now - 100L * 86_400_000L, nTotal = 1, nUp = 0, nSlow = 0, nDown = 1, nUnknown = 0, nFail = 1, latN = 0, latSum = 0, latMin = null, latMax = null),
        )
        val days = listOf(
            CheckDailyEntity(targetId = "s", localDate = "2026-06-01", nTotal = 10, nUp = 10, nSlow = 0, nDown = 0, nUnknown = 0, nFail = 0, latN = 10, latSum = 100, latMin = 8, latMax = 12),
            CheckDailyEntity(targetId = "s", localDate = "2020-01-01", nTotal = 1, nUp = 0, nSlow = 0, nDown = 1, nUnknown = 0, nFail = 1, latN = 0, latSum = 0, latMin = null, latMax = null),
        )
        val day = historyView(HistoryWindow.LAST_24H, now, "UTC", samples, hours, days)
        assertEquals(listOf("UP"), day.bars.map { it.status })
        assertEquals(100.0, day.uptimePct!!, 0.01)
        val quarter = historyView(HistoryWindow.LAST_90D, now, "UTC", samples, hours, days)
        assertEquals(listOf("DOWN"), quarter.bars.map { it.status })
        assertEquals(75.0, quarter.uptimePct!!, 0.01)
        val year = historyView(HistoryWindow.LAST_12M, 1_781_000_000_000L, "UTC", samples, hours, days)
        assertEquals(listOf("UP"), year.bars.map { it.status })
    }

    @Test
    fun maintenanceIsDueAtMostHourly() {
        assertTrue(historyMaintenanceDue(10_000, 0))
        assertEquals(false, historyMaintenanceDue(3_600_000, 1))
        assertTrue(historyMaintenanceDue(3_600_000, 0))
        assertTrue(historyMaintenanceDue(7_200_000, 3_600_000))
    }

    @Test
    fun emptyWindowHasNoUptime() {
        val view = historyView(HistoryWindow.LAST_24H, 0, "UTC", emptyList(), emptyList(), emptyList())
        assertNull(view.uptimePct)
        assertTrue(view.bars.isEmpty())
    }
}
