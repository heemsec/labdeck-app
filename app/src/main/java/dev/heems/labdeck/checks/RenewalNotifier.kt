package dev.heems.labdeck.checks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import dev.heems.labdeck.R

fun postRenewalNotice(context: Context, text: String) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    ensureHomelabChannels(context)
    if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled()) return
    val notification = NotificationCompat.Builder(context, "cert_change")
        .setSmallIcon(R.drawable.ic_check_circle)
        .setContentTitle(text)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(
            NotificationCompat.Builder(context, "cert_change")
                .setSmallIcon(R.drawable.ic_check_circle)
                .setContentTitle("HomeLab Deck")
                .setContentText("A certificate changed.")
                .build(),
        )
        .setSilent(true)
        .build()
    manager.notify(renewalNoticeId(text), notification)
}

fun renewalNoticeId(text: String): Int {
    val host = text.substringAfter("for ", "").substringBefore(" (").trim().ifBlank { text }
    return "cert:$host".hashCode()
}
