package dev.heems.labdeck.ui.brand

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrandCopyTest {
    @Test
    fun taglineIsOnePlainLineAndAnEmptyLineHides() {
        assertEquals("Your homelab, at a glance.", Brand.TAGLINE)
        assertTrue(showsTagline(Brand.TAGLINE))
        assertFalse(showsTagline(""))
        assertFalse(showsTagline("   "))
    }

    @Test
    fun theSupportAddressIsOnlyOnTheLegalPages() {
        assertTrue(legalBody(LegalPage.Privacy).contains(Brand.SUPPORT_EMAIL))
        assertTrue(legalBody(LegalPage.Terms).contains(Brand.SUPPORT_EMAIL))
        assertFalse(legalBody(LegalPage.Privacy).contains("mailto:"))
        assertFalse(legalBody(LegalPage.Terms).contains("Source on GitHub"))
        assertTrue(legalBody(LegalPage.Privacy).contains("Sentry in the United States"))
        assertEquals("https://heemsec.github.io/labdeck-app/privacy.html", Brand.PRIVACY_URL)
        assertTrue(legalBody(LegalPage.Privacy).contains(Brand.PRIVACY_URL))
    }

    @Test
    fun theAboutFooterIsTheConfirmedLine() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(
            "No ads. No tracking. Your data stays on this device.",
            context.getString(R.string.settings_footer),
        )
    }
}
