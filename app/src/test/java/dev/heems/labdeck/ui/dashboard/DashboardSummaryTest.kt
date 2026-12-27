package dev.heems.labdeck.ui.dashboard

import dev.heems.labdeck.checks.Status
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardSummaryTest {
    @Test
    fun summaryCountsEachStatusOnce() {
        val summary = dashboardStatusSummary(
            listOf(Status.UP, Status.SLOW, Status.DOWN, Status.UNKNOWN, Status.UP),
        )
        assertEquals(
            listOf(Status.DOWN to 1, Status.SLOW to 1, Status.UNKNOWN to 1, Status.UP to 2),
            summary,
        )
    }

    @Test
    fun summaryOmitsMissingStatuses() {
        assertEquals(listOf(Status.UNKNOWN to 3), dashboardStatusSummary(List(3) { Status.UNKNOWN }))
    }

    @Test
    fun verdictDoesNotRepeatAway() {
        assertEquals("2 not up", verdict(up = 3, total = 5))
        assertEquals("All systems up", verdict(up = 5, total = 5))
    }
}
