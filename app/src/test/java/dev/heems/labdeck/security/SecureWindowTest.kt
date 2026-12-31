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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecureWindowTest {
    @Test
    fun applySecureWindowSetsFlagSecureWhenSettingOrSecretsAreOn() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val window = activity.window
        applySecureWindow(window, settingOn = false, showingSecrets = false, lockOn = false)
        assertEquals(0, window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)

        applySecureWindow(window, settingOn = true, showingSecrets = false, lockOn = false)
        assertTrue(window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)

        applySecureWindow(window, settingOn = false, showingSecrets = true, lockOn = false)
        assertTrue(window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)

        applySecureWindow(window, settingOn = false, showingSecrets = false, lockOn = true)
        assertEquals(0, window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)

        applySecureWindow(window, settingOn = true, showingSecrets = true, lockOn = true)
        assertTrue(window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)

        applySecureWindow(window, settingOn = false, showingSecrets = false, lockOn = false)
        assertEquals(0, window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
        activity.finish()
    }

    @Test
    fun secretsVisibleOnlyWhenAFieldHasText() {
        assertFalse(secretsVisible("", ""))
        assertTrue(secretsVisible("passphrase", ""))
        assertTrue(secretsVisible("", "again"))
    }
}
