package dev.heems.labdeck.checks

import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomelabNotifierTest {
    @Test
    fun postsSilentRecoveryWithSixHourTimeout() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val alert = planStatusAlert("svc", "nas", AlertNote("RECOVERED", silent = true))
        postHomelabAlerts(context, listOf(alert))
        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = shadowOf(manager).getNotification("target:svc", 0)
        assertEquals("status_recovered", notification.channelId)
        assertEquals(RECOVERED_TIMEOUT_MS, notification.timeoutAfter)
        assertEquals(null, notification.sound)
        val opened = shadowOf(notification.contentIntent).savedIntent
        assertEquals("svc", opened.getStringExtra(dev.heems.labdeck.checks.EXTRA_OPEN_HISTORY))
        val channel = manager.getNotificationChannel("status_recovered")
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        val down = manager.getNotificationChannel("status_down")
        assertEquals(NotificationManager.IMPORTANCE_HIGH, down.importance)
        val cert = manager.getNotificationChannel("cert_expiry")
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, cert.importance)
        val downAlert = planStatusAlert("svc", "nas", AlertNote("DOWN", silent = false))
        postHomelabAlerts(context, listOf(downAlert))
        val downNote = shadowOf(manager).getNotification("target:svc", 0)
        assertEquals("Diagnose", downNote.actions.single().title.toString())
        val diagnose = shadowOf(downNote.actions.single().actionIntent).savedIntent
        assertEquals("svc", diagnose.getStringExtra(EXTRA_OPEN_DIAGNOSE))
    }

    @Test
    fun sameKeyRenewalPostsASilentNoticeWithThePort() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        postRenewalNotice(context, "Certificate renewed for nas.example.lab:443 (same key)")
        val manager = context.getSystemService(NotificationManager::class.java)
        val notes = shadowOf(manager).allNotifications
        assertEquals(1, notes.size)
        assertEquals("cert_change", notes.single().channelId)
        assertEquals("Certificate renewed for nas.example.lab:443 (same key)", notes.single().extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, manager.getNotificationChannel("cert_change").importance)
        assertEquals("homelab", manager.getNotificationChannel("cert_change").group)
        val again = renewalNoticeId("Certificate renewed for nas.example.lab:443 (same key)")
        assertEquals(again, renewalNoticeId("Certificate renewed for nas.example.lab:443 (same key)"))
        org.junit.Assert.assertTrue(again != renewalNoticeId("Certificate renewed for other.example.lab:443 (same key)"))
    }
}
