package dev.heems.labdeck.export

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.SettingsStore
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.security.SecretBox
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExportRoundTripTest {
    @Test
    fun servicesSurviveAnExportAndImport() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val settings = SettingsStore(context)
        val secrets = SecretBox(context)
        database.services().upsert(
            ServiceEntity(id = "nas", name = "NAS", groupName = "Server", url = "https://nas.example.lab", iconKey = "", checkType = "HTTP", needsAttention = true, dependsOnServiceId = "pve"),
        )
        database.services().upsert(
            ServiceEntity(id = "pve", name = "Proxmox", groupName = "Server", url = "https://pve.example.lab", iconKey = "", checkType = "HTTP"),
        )
        secrets.put(SecretBox.HOME_ASSISTANT, "https://ha.example.lab\nTEST-TOKEN-NOT-REAL")
        settings.setSuffixes("example.lab, lab")
        settings.setDisplayKeepAwake("ALWAYS")
        settings.setDisplayNight(true)
        settings.setDisplayPixelShift(false)
        settings.setDisplayRefreshSeconds(60)
        val payload = ExportStore.snapshot(database, settings, secrets, includeSecrets = true)
        database.services().deleteAll()
        settings.setSuffixes("lab")
        settings.setDisplayKeepAwake("NEVER")
        settings.setDisplayNight(false)
        settings.setDisplayPixelShift(true)
        settings.setDisplayRefreshSeconds(15)
        secrets.put(SecretBox.PROXMOX, "https://old.example.lab\nOLD-TOKEN")
        ExportStore.replace(
            database,
            settings,
            secrets,
            payload,
            LanGate(resolver = { listOf("192.168.1.20") }),
            boundOrigins = setOf("https://ha.example.lab:443"),
        )
        val restored = database.services().list().associateBy { it.id }
        assertEquals("NAS", restored.getValue("nas").name)
        assertEquals(true, restored.getValue("nas").needsAttention)
        assertEquals("pve", restored.getValue("nas").dependsOnServiceId)
        assertEquals("https://ha.example.lab\nTEST-TOKEN-NOT-REAL", secrets.get(SecretBox.HOME_ASSISTANT))
        assertEquals(null, secrets.get(SecretBox.PROXMOX))
        assertEquals("example.lab, lab", settings.readNow().suffixes)
        assertEquals("ALWAYS", settings.readNow().displayKeepAwake)
        assertEquals(true, settings.readNow().displayNight)
        assertEquals(false, settings.readNow().displayPixelShift)
        assertEquals(60, settings.readNow().displayRefreshSeconds)
        database.close()
    }
}
