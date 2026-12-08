package dev.heems.labdeck.ui.services

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.HostResolver
import dev.heems.labdeck.net.LanGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServicesCatalogTest {
    @Test
    fun searchGroupsAndOrders() {
        val services = listOf(
            sample("b", "Zigbee", "https://zigbee.example.lab/", favorite = false, sort = 2),
            sample("a", "Media", "https://plex.example.lab/", favorite = true, sort = 2),
            sample("c", "Media", "http://192.168.1.20/", favorite = true, sort = 1),
            sample("d", "Media", "https://jelly.example.lab/", favorite = false, sort = 0),
        )
        assertEquals(listOf("c"), groupServices(services, "192.168.1").flatMap { it.services }.map { it.id })
        val sections = groupServices(services)
        assertEquals(listOf("Favorites", "Media", "Zigbee"), sections.map { it.title })
        assertEquals(listOf("c", "a"), sections.first().services.map { it.id })
        assertEquals(listOf("d"), sections[1].services.map { it.id })
        assertEquals("a", singleMatch(services, "plex")?.id)
        assertEquals(null, singleMatch(services, "media"))
    }

    @Test
    fun favoritesReorderBySort() {
        val favorites = listOf(
            sample("a", "Home", "https://a.example.lab/", favorite = true, sort = 0),
            sample("b", "Home", "https://b.example.lab/", favorite = true, sort = 1),
            sample("c", "Home", "https://c.example.lab/", favorite = true, sort = 2),
        )
        val moved = reorderFavorites(favorites, "c", "a")
        assertEquals(listOf("c", "a", "b"), moved.map { it.id })
        assertEquals(listOf(0, 1, 2), moved.map { it.sortOrder })
    }

    @Test
    fun columnsFollowTheWindow() {
        assertEquals(3, launcherColumns(390, grid = true))
        assertEquals(4, launcherColumns(500, grid = true))
        assertTrue(launcherColumns(840, grid = true) >= 6)
        assertEquals(1, launcherColumns(840, grid = false))
    }

    @Test
    fun searchReadsTags() {
        val services = listOf(sample("a", "Home", "https://ha.example.lab/", favorite = false, sort = 0).copy(tags = "automation, smart home"))
        assertEquals("a", rankServices(services, "automation").single().id)
    }

    @Test
    fun launchGoesThroughLanGate() {
        val gate = LanGate(resolver = HostResolver { listOf("192.168.1.20") })
        val allowed = launchDecision(gate, "https://nas.example.lab/")
        assertTrue(allowed.allowed)
        assertEquals(listOf("192.168.1.20"), allowed.connectIps)
        val blocked = launchDecision(gate, "https://example.com/")
        assertFalse(blocked.allowed)
    }

    private fun sample(id: String, group: String, url: String, favorite: Boolean, sort: Int) = ServiceEntity(
        id = id,
        name = id,
        groupName = group,
        url = url,
        iconKey = "",
        checkType = "HTTP",
        sortOrder = sort,
        favorite = favorite,
    )
}
