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
        eraseAllLocalData(context, db, settings)
        assertTrue(db.services().list().isEmpty())
        assertFalse(icon.exists())
        assertFalse(File(context.filesDir, "homelab.tinkkeyset").exists())
        assertEquals("", settings.readNow().probeHost)
        assertFalse(settings.readNow().onboardingDone)
        db.close()
    }
}
