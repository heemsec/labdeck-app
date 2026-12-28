package dev.heems.labdeck.checks

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import dev.heems.labdeck.MainActivity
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

fun postDeviceAction(context: Context, text: String) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    ensureHomelabChannels(context)
    if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled()) return
    val notification = NotificationCompat.Builder(context, "device_actions")
        .setSmallIcon(R.drawable.ic_error_filled)
        .setContentTitle(text)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(
            NotificationCompat.Builder(context, "device_actions")
                .setSmallIcon(R.drawable.ic_error_filled)
                .setContentTitle("HomeLab Deck")
                .setContentText("A device action finished.")
                .build(),
        )
        .setSilent(true)
        .build()
    manager.notify("device:${text.hashCode()}", 0, notification)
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
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(
            NotificationCompat.Builder(context, alert.channelId)
                .setSmallIcon(R.drawable.ic_check_circle)
                .setContentTitle("HomeLab Deck")
                .setContentText("A service status changed.")
                .build(),
        )
        .setSilent(alert.silent)
        .setOngoing(alert.ongoing)
        .setGroupSummary(alert.summary)
    if (alert.silent) builder.setVibrate(longArrayOf())
    alert.timeoutAfterMs?.let { builder.setTimeoutAfter(it) }
    alert.group?.let {
        builder.setGroup(it)
        builder.setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
    }
    if (!alert.summary && alert.tag.startsWith("target:")) {
        builder.setContentIntent(historyIntent(context, alert.tag.removePrefix("target:")))
        builder.setAutoCancel(!alert.ongoing)
        alert.diagnoseId?.let { id ->
            builder.addAction(0, "Diagnose", diagnoseIntent(context, id))
        }
    }
    if (!alert.summary && alert.tag.startsWith("cert:")) {
        builder.setContentIntent(certIntent(context, alert.tag.removePrefix("cert:")))
        builder.setAutoCancel(true)
    }
    if (alert.tag.startsWith("outage:group") || alert.openDashboard) {
        builder.setContentIntent(dashboardIntent(context))
        builder.setAutoCancel(true)
        builder.setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
    }
    return builder.build()
}

const val EXTRA_OPEN_HISTORY = "dev.heems.labdeck.OPEN_HISTORY"
const val EXTRA_OPEN_CERT = "dev.heems.labdeck.OPEN_CERT"
const val EXTRA_OPEN_DIAGNOSE = "dev.heems.labdeck.OPEN_DIAGNOSE"
const val EXTRA_OPEN_DASHBOARD = "dev.heems.labdeck.OPEN_DASHBOARD"

private fun historyIntent(context: Context, serviceId: String): PendingIntent {
    val intent = Intent(context, dev.heems.labdeck.ShortcutEntryActivity::class.java).apply {
        putExtra(EXTRA_OPEN_HISTORY, serviceId)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context,
        serviceId.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

private fun diagnoseIntent(context: Context, serviceId: String): PendingIntent {
    val intent = Intent(context, dev.heems.labdeck.ShortcutEntryActivity::class.java).apply {
        putExtra(EXTRA_OPEN_DIAGNOSE, serviceId)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context,
        serviceId.hashCode() + 17,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

private fun dashboardIntent(context: Context): PendingIntent {
    val intent = Intent(context, dev.heems.labdeck.ShortcutEntryActivity::class.java).apply {
        putExtra(EXTRA_OPEN_DASHBOARD, true)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context,
        91,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

private fun certIntent(context: Context, host: String): PendingIntent {
    val intent = Intent(context, dev.heems.labdeck.ShortcutEntryActivity::class.java).apply {
        putExtra(EXTRA_OPEN_CERT, host)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context,
        host.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
