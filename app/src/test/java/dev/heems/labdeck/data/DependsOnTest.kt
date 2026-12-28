package dev.heems.labdeck.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.net.LanGate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DependsOnTest {
    @Test
    fun aParentThatAlreadyDependsOnThisServiceIsACycle() {
        val nas = ServiceEntity("nas", "NAS", "Server", "https://nas.example.lab", "", "HTTP", dependsOnServiceId = "plex")
        val plex = ServiceEntity("plex", "Plex", "Server", "https://plex.example.lab", "", "HTTP")
        assertTrue(dependsOnWouldCycle(listOf(nas, plex), "plex", "nas"))
        assertFalse(dependsOnWouldCycle(listOf(nas, plex), "nas", "plex"))
        val git = ServiceEntity("git", "Git", "Server", "https://git.example.lab", "", "HTTP", dependsOnServiceId = "nas")
        assertTrue(dependsOnWouldCycle(listOf(nas, plex, git), "plex", "git"))
    }

    @Test
    fun deletingADeviceClearsServiceLinksToIt() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val repository = LabDeckRepository(database, LanGate(resolver = { listOf("192.168.1.20") }))
        database.devices().upsert(DeviceEntity("pve", "Proxmox", "pve.example.lab", "TCP"))
        database.services().upsert(
            ServiceEntity("git", "Git", "Server", "https://git.example.lab", "", "HTTP", dependsOnDeviceId = "pve"),
        )
        repository.deleteDevice("pve")
        assertNull(database.devices().get("pve"))
        assertNull(database.services().get("git")!!.dependsOnDeviceId)
        database.close()
    }

    @Test
    fun savingACyclicDependsOnDropsTheLink() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val repository = LabDeckRepository(database, LanGate(resolver = { listOf("192.168.1.20") }))
        database.services().upsert(ServiceEntity("nas", "NAS", "Server", "https://nas.example.lab/", "", "HTTP", dependsOnServiceId = "plex"))
        repository.save(ServiceEntity("plex", "Plex", "Server", "https://plex.example.lab/", "", "HTTP", dependsOnServiceId = "nas"))
        assertEquals(null, database.services().get("plex")!!.dependsOnServiceId)
        database.close()
    }
}
