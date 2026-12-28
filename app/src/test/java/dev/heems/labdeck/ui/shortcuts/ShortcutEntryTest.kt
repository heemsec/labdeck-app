package dev.heems.labdeck.ui.shortcuts

import android.content.Intent
import dev.heems.labdeck.MainActivity
import dev.heems.labdeck.ShortcutEntryActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortcutEntryTest {
    @Test
    fun parserRejectsUnknownActionBadIdAndHistory() {
        assertNull(EntryParser.parse(Intent("dev.heems.labdeck.UNKNOWN")))
        val bad = Intent(ACTION_OPEN_SERVICE).putExtra(EXTRA_SERVICE_ID, "has space")
        assertNull(EntryParser.parse(bad))
        val history = Intent(ACTION_RECHECK).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(EntryParser.parse(history))
        assertEquals(Entry.Recheck, EntryParser.parse(Intent(ACTION_RECHECK)))
        assertEquals(Entry.OpenService("svc-1"), EntryParser.parse(Intent(ACTION_OPEN_SERVICE).putExtra(EXTRA_SERVICE_ID, "svc-1")))
        assertEquals(Entry.OpenService("demo-0"), EntryParser.parse(Intent(ACTION_OPEN_SERVICE).putExtra(EXTRA_SERVICE_ID, "demo-0")))
        assertEquals(Entry.OpenDiagnose("svc-1"), EntryParser.parse(Intent().putExtra("dev.heems.labdeck.OPEN_DIAGNOSE", "svc-1")))
        assertEquals(Entry.OpenDashboard, EntryParser.parse(Intent().putExtra("dev.heems.labdeck.OPEN_DASHBOARD", true)))
        assertFalse(dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen("demo-0", demoMode = true))
    }

    @Test
    fun cancelledUnlockDropsTheHeldEntryAndTtlExpires() {
        PendingEntryStore.drop()
        PendingEntryStore.hold(Entry.Recheck, now = 1_000)
        PendingEntryStore.drop()
        assertNull(PendingEntryStore.take(1_100))
        PendingEntryStore.hold(Entry.Recheck, now = 1_000)
        assertNull(PendingEntryStore.take(1_000 + PendingEntryStore.TTL_MS + 1))
        PendingEntryStore.hold(Entry.Destination("Services"), now = 5_000)
        assertEquals(Entry.Destination("Services"), PendingEntryStore.take(5_100))
    }

    @Test
    fun trampolineForwardsWithoutClearTask() {
        PendingEntryStore.drop()
        val controller = Robolectric.buildActivity(ShortcutEntryActivity::class.java, Intent(ACTION_RECHECK)).setup()
        val started = shadowOf(controller.get()).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK == 0)
        assertTrue(controller.get().isFinishing)
        assertTrue(PendingEntryStore.launchAccepted(started))
        assertEquals(Entry.Recheck, PendingEntryStore.take())
    }

    @Test
    fun externalLaunchDoesNotCarryTheInternalToken() {
        val external = Intent(ACTION_OPEN_SERVICE).putExtra(EXTRA_SERVICE_ID, "svc-1")
        assertEquals(Entry.OpenService("svc-1"), EntryParser.parse(external))
        assertTrue(!PendingEntryStore.launchAccepted(external))
        PendingEntryStore.hold(Entry.OpenService("svc-1"), now = 1_000)
        PendingEntryStore.drop()
        assertNull(PendingEntryStore.take(1_100))
    }
}
