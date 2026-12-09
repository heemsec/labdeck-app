package dev.heems.labdeck.ui.browser

import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserSessionsTest {
    @Test
    fun keepsOneWebViewAcrossAPaneChange() {
        val sessions = BrowserSessions()
        val context = RuntimeEnvironment.getApplication()
        var loads = 0
        val first = sessions.obtain("nas") { WebView(context).also { loads += 1 } }
        val slot = sessions.slot("nas")
        slot.loaded = true
        slot.phase = BrowserPhase.Page
        val second = sessions.obtain("nas") { WebView(context).also { loads += 1 } }
        assertSame(first, second)
        assertEquals(1, loads)
        assertEquals(BrowserPhase.Page, sessions.slot("nas").phase)
        assertTrue(slot.loaded)
        sessions.destroy("nas")
        assertFalse(sessions.slot("nas").loaded)
    }
}
