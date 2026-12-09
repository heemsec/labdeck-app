package dev.heems.labdeck.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CleartextOptInTest {
    @Test
    fun deletingOrChangingTheOriginRemovesTheOptIn() = runBlocking {
        val settings = SettingsStore(ApplicationProvider.getApplicationContext<Context>())
        val old = "http://adguard.example.lab:80"
        val kept = "http://nas.example.lab:80"
        settings.setCleartextHost(old, true)
        settings.setCleartextHost(kept, true)
        val removed = cleartextOriginToForget("http://adguard.example.lab/control", "http://other.example.lab/")
        settings.setCleartextHost(removed!!, false)
        val hosts = settings.readNow().cleartextHosts.lineSequence().map { it.trim() }.toSet()
        assertFalse(old in hosts)
        assertTrue(kept in hosts)
        val deleted = cleartextOriginToForget("http://nas.example.lab/", null)
        settings.setCleartextHost(deleted!!, false)
        assertFalse(settings.readNow().cleartextHosts.lineSequence().any { it.trim() == kept })
    }
}
