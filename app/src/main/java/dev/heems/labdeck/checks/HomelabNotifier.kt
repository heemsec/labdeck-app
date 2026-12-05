package dev.heems.labdeck.checks

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import dev.heems.labdeck.R

fun postHomelabAlerts(context: Context, alerts: List<PlannedAlert>) {
    if (alerts.isEmpty()) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled()) return
    ensureChannels(manager)
    alerts.forEach { alert -> manager.notify(alert.tag, 0, buildNotification(context, alert)) }
}

fun cancelHomelabAlert(context: Context, tag: String) {
    context.getSystemService(NotificationManager::class.java)?.cancel(tag, 0)
}

fun alertsEnabled(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled()) return false
    val channel = manager.getNotificationChannel("status_down")
    return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
}

fun ensureHomelabChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    ensureChannels(manager)
}

private fun ensureChannels(manager: NotificationManager) {
    manager.createNotificationChannelGroup(NotificationChannelGroup("homelab", "Homelab"))
    manager.createNotificationChannel(channel("status_down", "Service down", NotificationManager.IMPORTANCE_HIGH))
    manager.createNotificationChannel(channel("status_recovered", "Service recovered", NotificationManager.IMPORTANCE_DEFAULT))
    manager.createNotificationChannel(channel("cert_expiry", "Certificate expiry", NotificationManager.IMPORTANCE_DEFAULT))
    manager.createNotificationChannel(channel("cert_change", "Certificate changes", NotificationManager.IMPORTANCE_DEFAULT))
    manager.createNotificationChannel(channel("device_actions", "Device actions", NotificationManager.IMPORTANCE_DEFAULT))
}

private fun channel(id: String, name: String, importance: Int) =
    NotificationChannel(id, name, importance).apply { group = "homelab" }

private fun buildNotification(context: Context, alert: PlannedAlert): android.app.Notification {
    val builder = NotificationCompat.Builder(context, alert.channelId)
        .setSmallIcon(R.drawable.ic_check_circle)
        .setContentTitle(alert.title)
        .setContentText(alert.body)
        .setSilent(alert.silent)
        .setOngoing(alert.ongoing)
        .setGroupSummary(alert.summary)
    if (alert.silent) builder.setVibrate(longArrayOf())
    alert.timeoutAfterMs?.let { builder.setTimeoutAfter(it) }
    alert.group?.let {
        builder.setGroup(it)
        builder.setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
    }
    return builder.build()
}
