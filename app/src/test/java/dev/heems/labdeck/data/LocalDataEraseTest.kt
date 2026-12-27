package dev.heems.labdeck.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        context.getSharedPreferences("labdeck_secret_values", Context.MODE_PRIVATE)
            .edit().putString("adguard-credentials", "stored").commit()
        context.getSharedPreferences("tools", Context.MODE_PRIVATE)
            .edit().putString("tool_recent_targets", "nas.example.lab").commit()
        dev.heems.labdeck.widget.WidgetPicks(context).put(3, listOf("svc"))
        val sessions = dev.heems.labdeck.ui.browser.BrowserSessions()
        sessions.obtain("svc", context, "https://nas.example.lab/") { android.webkit.WebView(it) }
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
        eraseAllLocalData(
            context,
            db,
            settings,
            sessions,
            hooks = EraseHooks(
                profileNames = { listOf("svc-open") },
                deleteProfile = { throw IllegalStateException("profile still loaded") },
            ),
        )
        assertTrue(db.services().list().isEmpty())
        assertFalse(icon.exists())
        assertNull(sessions.slot("svc").webView)
        assertEquals(null, context.getSharedPreferences("labdeck_secret_values", Context.MODE_PRIVATE).getString("adguard-credentials", null))
        assertEquals(null, context.getSharedPreferences("tools", Context.MODE_PRIVATE).getString("tool_recent_targets", null))
        assertTrue(dev.heems.labdeck.widget.WidgetPicks(context).get(3).isEmpty())
        assertTrue(PendingProfileWipe.read(context).contains("svc-open"))
        assertEquals(listOf("svc-open"), PendingProfileWipe.consume(context).filter { it == "svc-open" }.distinct())
        assertTrue(PendingProfileWipe.read(context).isEmpty())
        assertEquals(0, manager.activeNotifications.size)
        assertEquals("", settings.readNow().probeHost)
        assertFalse(settings.readNow().onboardingDone)
        db.close()
    }

    @Test
    fun deletingAServiceRecordsAProfileThatIsStillLoaded() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        dev.heems.labdeck.data.deleteServiceProfile(context, "svc") { listOf("svc-svc") }
        assertTrue(PendingProfileWipe.read(context).contains("svc-svc"))
    }
}
