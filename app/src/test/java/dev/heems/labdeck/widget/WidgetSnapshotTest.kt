package dev.heems.labdeck.widget

import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.ServiceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSnapshotTest {
    @Test
    fun statesCoverUpDownStaleAwayAndEmpty() {
        assertEquals(WidgetVerdict.NOT_SET_UP, widgetSnapshot(emptyList(), emptyMap(), emptyList(), 0, false).verdict)
        val services = listOf(service("a", "NAS"), service("b", "DNS"))
        val now = 1_000_000L
        val up = widgetSnapshot(services, mapOf("a" to result("a", "UP", now), "b" to result("b", "UP", now)), listOf("a", "b"), now, false)
        assertEquals(WidgetVerdict.ALL_UP, up.verdict)
        assertEquals(2, up.rows.size)
        val down = widgetSnapshot(services, mapOf("a" to result("a", "DOWN", now), "b" to result("b", "UP", now)), listOf("a", "b"), now, false)
        assertEquals(WidgetVerdict.DEGRADED, down.verdict)
        val stale = widgetSnapshot(services, mapOf("a" to result("a", "DOWN", now - 31L * 60_000L)), emptyList(), now, false)
        assertEquals(WidgetVerdict.STALE, stale.verdict)
        val away = widgetSnapshot(services, mapOf("a" to result("a", "UP", now)), emptyList(), now, true)
        assertEquals(WidgetVerdict.AWAY, away.verdict)
    }

    @Test
    fun updatesWaitAMinuteUnlessTheSnapshotChanges() {
        assertFalse(shouldPushWidget(120_000, 90_000, 1, 1))
        assertFalse(shouldPushWidget(100_000, 90_000, 2, 1))
        assertTrue(shouldPushWidget(160_000, 90_000, 2, 1))
    }

    @Test
    fun tileAndCollapseBranch() {
        assertEquals("Permission needed", tileLabel(false, true).second)
        assertEquals("Open HomeLab Deck", tileLabel(true, false).second)
        assertFalse(collapseUsesPendingIntent(33))
        assertTrue(collapseUsesPendingIntent(34))
    }

    private fun service(id: String, name: String) = ServiceEntity(
        id = id,
        name = name,
        groupName = "Server",
        url = "https://$id.example.lab/",
        iconKey = "",
        checkType = "HTTP",
    )

    private fun result(id: String, status: String, at: Long) = CheckResultEntity(
        targetId = id,
        timestamp = at,
        status = status,
        latencyMs = 12,
        error = null,
    )
}
