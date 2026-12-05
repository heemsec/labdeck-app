package dev.heems.labdeck.checks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import dev.heems.labdeck.R

fun postRenewalNotice(context: Context, text: String) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val channel = NotificationChannel("cert_renewed", "Certificate renewals", NotificationManager.IMPORTANCE_LOW).apply {
        setSound(null, null)
        enableVibration(false)
    }
    manager.createNotificationChannel(channel)
    if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled()) return
    val notification = NotificationCompat.Builder(context, "cert_renewed")
        .setSmallIcon(R.drawable.ic_check_circle)
        .setContentTitle(text)
        .setSilent(true)
        .build()
    manager.notify(text.hashCode(), notification)
}
