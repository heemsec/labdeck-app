package dev.heems.labdeck.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreTest {
    @Test
    fun flagSecureDefaultsToFalseAndKeepsAnExplicitOn() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context)
        settings.clearAll()
        assertFalse(LabSettings().flagSecure)
        assertFalse(settings.readNow().flagSecure)
        settings.setFlagSecure(true)
        assertTrue(settings.readNow().flagSecure)
        settings.setFlagSecure(false)
        assertFalse(settings.readNow().flagSecure)
    }
}
