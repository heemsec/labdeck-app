package dev.heems.labdeck.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalDataEraseTest {
    @Test
    fun typedEraseClearsRoomFilesAndSettings() = runBlocking {
        assertFalse(erasePhraseMatches("erase"))
        assertFalse(erasePhraseMatches("ERASED"))
        assertTrue(erasePhraseMatches(" ERASE "))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val icon = File(context.filesDir, "favicons/svc.png")
        icon.parentFile?.mkdirs()
        icon.writeText("icon")
        File(context.filesDir, "homelab.tinkkeyset").writeText("key")
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        manager.notify(7, androidx.core.app.NotificationCompat.Builder(context, "status_down").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("down").build())
        val db = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        db.services().upsert(
            ServiceEntity(
                id = "svc",
                name = "Nas",
                groupName = "Server",
                url = "https://nas.example.lab/",
                iconKey = "",
                checkType = "HTTP",
            ),
        )
        val settings = SettingsStore(context)
        settings.setProbe("nas.example.lab")
        var secrets = 0
        var shortcuts = 0
        var profiles = 0
        eraseAllLocalData(
            context,
            db,
            settings,
            hooks = EraseHooks(
                profileNames = { listOf("svc-nas", "Default") },
                deleteProfile = { profiles += 1 },
                removeDynamicShortcuts = { shortcuts += 1 },
                clearSecrets = { secrets += 1 },
            ),
        )
        assertTrue(db.services().list().isEmpty())
        assertFalse(icon.exists())
        assertTrue(File(context.filesDir, "homelab.tinkkeyset").exists())
        assertEquals(1, secrets)
        assertEquals(1, shortcuts)
        assertEquals(1, profiles)
        assertEquals(0, manager.activeNotifications.size)
        assertEquals("", settings.readNow().probeHost)
        assertFalse(settings.readNow().onboardingDone)
        db.close()
    }
}
