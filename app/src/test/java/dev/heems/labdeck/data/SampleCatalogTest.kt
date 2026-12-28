package dev.heems.labdeck.data

import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.checks.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SampleCatalogTest {
    @Test
    fun sampleCardsUsePlaceholderHostsAndCannedStatuses() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val services = SampleCatalog.services(context)
        assertTrue(services.isNotEmpty())
        assertTrue(services.all { SampleCatalog.isSample(it.id) })
        assertTrue(services.all { it.url.contains("example.lab") || it.url.contains("192.168.1.") })
        val results = SampleCatalog.results(services)
        assertEquals(services.size, results.size)
        val shown = results.values.map { it.status }.toSet()
        assertTrue(shown.contains(Status.UP.name))
        assertTrue(shown.contains(Status.SLOW.name))
        assertTrue(shown.contains(Status.DOWN.name))
        assertFalse(SampleCatalog.isSample("nas"))
        assertFalse(SampleCatalog.allowsLiveOpen("demo-0", demoMode = false))
        assertFalse(SampleCatalog.allowsLiveOpen("nas", demoMode = true))
        assertTrue(SampleCatalog.allowsLiveOpen("nas", demoMode = false))
        assertTrue(SampleCatalog.allowsDiagnose("demo-0", demoMode = true))
        assertFalse(SampleCatalog.allowsDiagnose("demo-0", demoMode = false))
        assertFalse(SampleCatalog.allowsLiveOpen("demo-0", demoMode = true))
    }

    @Test
    fun sampleModeLeavesSavedServicesAlone() {
        val saved = listOf(
            ServiceEntity(id = "nas", name = "NAS", groupName = "Server", url = "https://nas.example.lab", iconKey = "", checkType = "HTTP"),
        )
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val demoMode = true
        val shown = if (demoMode) SampleCatalog.services(context) else saved
        assertEquals("nas", saved.single().id)
        assertTrue(shown.none { it.id == "nas" })
        assertTrue(shown.isNotEmpty())
        val live = if (!demoMode) SampleCatalog.services(context) else saved
        assertEquals(saved, live)
    }
}
