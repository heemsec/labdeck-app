package dev.heems.labdeck.ui.browser

import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.ui.browserShownId
import dev.heems.labdeck.net.tls.TrustDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserSessionsTest {
    @Test
    fun keepsOneWebViewAcrossAPaneChangeAndSwapsTheActivityContext() {
        val sessions = BrowserSessions()
        val activity = RuntimeEnvironment.getApplication()
        var created = 0
        val first = sessions.obtain("nas", activity, "https://nas.example.lab/") { context ->
            created += 1
            assertTrue(context is MutableContextWrapper)
            WebView(context)
        }
        val slot = sessions.slot("nas")
        slot.loaded = true
        slot.phase = BrowserPhase.Page
        sessions.detach("nas")
        assertSame(activity.applicationContext, slot.wrapper?.baseContext)
        val second = sessions.obtain("nas", activity, "https://nas.example.lab/") { WebView(it).also { created += 1 } }
        assertSame(first, second)
        assertEquals(1, created)
        assertSame(activity, slot.wrapper?.baseContext)
        assertEquals(BrowserPhase.Page, slot.phase)
    }

    @Test
    fun closingDestroysTheWebViewAndTheOpenOneStays() {
        val sessions = BrowserSessions()
        val activity = RuntimeEnvironment.getApplication()
        val first = sessions.obtain("nas", activity, "https://nas.example.lab/") { WebView(it) }
        sessions.slot("nas").phase = BrowserPhase.Page
        assertSame(first, sessions.slot("nas").webView)
        sessions.visibleId = "nas"
        sessions.screenGone("nas")
        assertSame(first, sessions.slot("nas").webView)
        sessions.visibleId = null
        sessions.screenGone("nas")
        assertTrue(sessions.webViews().isEmpty())
    }

    @Test
    fun leavingDashboardOrServicesDestroysTheBrowserAndTheReturnRechecks() {
        val sessions = BrowserSessions()
        val activity = RuntimeEnvironment.getApplication()
        val first = sessions.obtain("nas", activity, "https://nas.example.lab/") { WebView(it) }
        sessions.slot("nas").phase = BrowserPhase.Page
        sessions.visibleId = browserShownId("Dashboard", "nas")
        sessions.screenGone("nas")
        assertSame(first, sessions.slot("nas").webView)
        sessions.visibleId = browserShownId("Settings", "nas")
        sessions.screenGone("nas")
        assertTrue(sessions.webViews().isEmpty())
        sessions.retainVisible()
        sessions.visibleId = browserShownId("Services", "nas")
        val second = sessions.obtain("nas", activity, "https://nas.example.lab/") { WebView(it) }
        assertTrue(first !== second)
        assertEquals(BrowserPhase.Checking, sessions.slot("nas").phase)
    }

    @Test
    fun aCertificateScreenInFrontDestroysTheHiddenBrowser() {
        val sessions = BrowserSessions()
        val activity = RuntimeEnvironment.getApplication()
        sessions.obtain("nas", activity, "https://nas.example.lab/") { WebView(it) }
        sessions.visibleId = dev.heems.labdeck.ui.browserShownId("Dashboard", "nas", covered = true)
        sessions.screenGone("nas")
        assertTrue(sessions.webViews().isEmpty())
    }

    @Test
    fun aNewWebViewResumesTimers() {
        val sessions = BrowserSessions()
        val activity = RuntimeEnvironment.getApplication()
        val before = sessions.timerResumes
        sessions.obtain("nas", activity, "https://nas.example.lab/") { WebView(it) }
        assertEquals(before + 1, sessions.timerResumes)
        sessions.pauseInBackground()
        sessions.obtain("other", activity, "https://other.example.lab/") { WebView(it) }
        assertEquals(before + 2, sessions.timerResumes)
    }

    @Test
    fun aChangedUrlDropsTheOldWebView() {
        val sessions = BrowserSessions()
        val activity = RuntimeEnvironment.getApplication()
        val first = sessions.obtain("nas", activity, "https://nas.example.lab/") { WebView(it) }
        val second = sessions.obtain("nas", activity, "https://other.example.lab/") { WebView(it) }
        assertTrue(first !== second)
        assertEquals("https://other.example.lab/", sessions.slot("nas").pageUrl)
    }

    @Test
    fun theFourthSessionEvictsTheLeastRecentlyUsed() {
        val sessions = BrowserSessions(maxLive = 3)
        val activity = RuntimeEnvironment.getApplication()
        listOf("a", "b", "c").forEach { id ->
            sessions.obtain(id, activity, "https://$id.example.lab/") { WebView(it) }
        }
        sessions.obtain("d", activity, "https://d.example.lab/") { WebView(it) }
        assertNull(sessions.slot("a").webView)
        assertTrue(sessions.slot("d").webView != null)
    }

    @Test
    fun callbacksFollowTheCurrentScreen() {
        val sessions = BrowserSessions()
        val slot = sessions.slot("nas")
        var seen = ""
        slot.hooks = BrowserSessions.Hooks(onNavigationBlocked = { url, _ -> seen = url })
        slot.hooks.onNavigationBlocked("https://old.example.lab/", "blocked")
        slot.hooks = BrowserSessions.Hooks(onTrust = { _, decision, _ -> seen = decision.toString() })
        slot.hooks.onTrust(HostKey.of("nas.example.lab", 443), TrustDecision.NeedsApproval(
            observed = dev.heems.labdeck.net.tls.ObservedCert(
                certSha256 = "AA",
                spkiSha256 = "BB",
                subject = "CN=nas.example.lab",
                issuer = "CN=nas.example.lab",
                sans = emptyList(),
                notBefore = 0,
                notAfter = 1,
                selfSigned = true,
                der = byteArrayOf(),
            ),
            chain = emptyList(),
            options = emptySet(),
            suggested = dev.heems.labdeck.net.tls.PinMode.LEAF,
            expired = false,
            nameMismatch = false,
        ), true)
        assertTrue(seen.contains("NeedsApproval"))
        assertTrue(!seen.contains("old.example.lab"))
    }

    @Test
    fun anOpenSessionSurvivesRotationAndResize() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(RuntimeEnvironment.getApplication())
        val model = ViewModelProvider(controller.get(), factory)[BrowserSessionModel::class.java]
        val view = model.sessions.obtain("nas", controller.get(), "https://nas.example.lab/") { WebView(it) }
        val hidden = model.sessions.obtain("dns", controller.get(), "https://dns.example.lab/") { WebView(it) }
        model.sessions.visibleId = "nas"
        val resized = Configuration(controller.get().resources.configuration)
        resized.orientation = Configuration.ORIENTATION_LANDSCAPE
        resized.screenWidthDp = 800
        resized.screenHeightDp = 360
        controller.configurationChange(resized)
        model.sessions.retainVisible()
        val again = ViewModelProvider(controller.get(), factory)[BrowserSessionModel::class.java]
        assertSame(model, again)
        assertSame(view, again.sessions.slot("nas").webView)
        assertTrue(again.sessions.webViews().none { it === hidden })
        assertEquals("nas", again.sessions.visibleId)
        assertEquals(800, controller.get().resources.configuration.screenWidthDp)
    }
}
