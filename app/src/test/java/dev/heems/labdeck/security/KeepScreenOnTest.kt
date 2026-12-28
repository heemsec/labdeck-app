package dev.heems.labdeck.security

import android.view.WindowManager
import dev.heems.labdeck.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeepScreenOnTest {
    @Test
    fun flagKeepScreenOnCanBeSetAndClearedWithoutAWakeLockPermission() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        applyKeepScreenOn(activity.window, true)
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        applyKeepScreenOn(activity.window, false)
        assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val manifest = File("src/main/AndroidManifest.xml").takeIf { it.exists() }
            ?: File("app/src/main/AndroidManifest.xml")
        assertFalse(manifest.readText().contains("WAKE_LOCK"))
        activity.finish()
    }
}
