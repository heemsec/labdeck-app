package dev.heems.labdeck.checks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutageNotifyTest {
    private val members = listOf(
        OutageMember("a", "NAS", "nas.example.lab"),
        OutageMember("b", "Plex", "nas.example.lab"),
        OutageMember("c", "Git", "git.example.lab"),
        OutageMember("d", "Wiki", "wiki.example.lab"),
    )

    @Test
    fun partialRecoveryKeepsTheRemainingDownServiceNotified() {
        val stored = listOf(StoredOutageGroup("outage:group:1", listOf("a", "b")))
        val recovered = listOf(planStatusAlert("b", "Plex", AlertNote("RECOVERED", silent = false)))
        val open = listOf(
            OpenDownService("a", "NAS", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("b", "Plex", muted = false, flapping = false, alertOpen = false, status = "UP"),
        )
        val result = reconcileOutageNotifications(recovered, open, stored, members, emptyList(), null, quiet = false)
        assertTrue(result.cancel.contains("outage:group:1"))
        assertTrue(result.post.any { it.tag == "target:a" && it.silent && it.kind == "DOWN" })
        assertTrue(result.post.any { it.tag == "target:b" && it.kind == "RECOVERED" })
        assertTrue(result.groups.isEmpty())
    }

    @Test
    fun unrelatedRecoveryDoesNotClearTheGroupedOutage() {
        val stored = listOf(StoredOutageGroup("outage:group:1", listOf("a", "b")))
        val recovered = listOf(planStatusAlert("c", "Git", AlertNote("RECOVERED", silent = false)))
        val open = listOf(
            OpenDownService("a", "NAS", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("b", "Plex", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("c", "Git", muted = false, flapping = false, alertOpen = false, status = "UP"),
        )
        val result = reconcileOutageNotifications(recovered, open, stored, members, emptyList(), null, quiet = false)
        assertFalse(result.cancel.contains("outage:group:1"))
        assertTrue(result.groups.single().memberIds == listOf("a", "b"))
        assertTrue(result.post.any { it.tag == "target:c" && it.kind == "RECOVERED" })
        assertTrue(result.post.none { it.tag == "outage:group:1" })
    }

    @Test
    fun successiveGroupsKeepTheEarlierUnresolvedOutage() {
        val stored = listOf(StoredOutageGroup("outage:group:1", listOf("a", "b")))
        val downs = listOf(
            planStatusAlert("c", "Git", AlertNote("DOWN", silent = false)),
            planStatusAlert("d", "Wiki", AlertNote("DOWN", silent = false)),
        )
        val open = listOf(
            OpenDownService("a", "NAS", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("b", "Plex", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("c", "Git", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("d", "Wiki", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
        )
        val result = reconcileOutageNotifications(downs, open, stored, members, emptyList(), null, quiet = false)
        assertEquals(2, result.groups.size)
        assertTrue(result.groups.any { it.tag == "outage:group:1" && it.memberIds == listOf("a", "b") })
        assertTrue(result.groups.any { it.tag == "outage:group:2" && it.memberIds.containsAll(listOf("c", "d")) })
        assertFalse(result.cancel.contains("outage:group:1"))
        assertTrue(result.post.any { it.tag == "outage:group:2" })
    }

    @Test
    fun mutedOrDeletedMembersDropOutAndTheRestStayCovered() {
        val stored = listOf(StoredOutageGroup("outage:group:1", listOf("a", "b", "c")))
        val open = listOf(
            OpenDownService("a", "NAS", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("b", "Plex", muted = true, flapping = false, alertOpen = false, status = "DOWN"),
        )
        val result = reconcileOutageNotifications(emptyList(), open, stored, members, emptyList(), null, quiet = true)
        assertTrue(result.cancel.contains("outage:group:1"))
        assertTrue(result.post.any { it.tag == "target:a" && it.silent })
    }

    @Test
    fun storedGroupsSurviveARestartRoundTrip() {
        val encoded = encodeOutageGroups(listOf(StoredOutageGroup("outage:group:3", listOf("a", "b"))))
        assertEquals(listOf(StoredOutageGroup("outage:group:3", listOf("a", "b"))), decodeOutageGroups(encoded))
    }
}
