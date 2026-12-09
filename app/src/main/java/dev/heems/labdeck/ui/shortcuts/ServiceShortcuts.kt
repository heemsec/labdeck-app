package dev.heems.labdeck.ui.shortcuts

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.heems.labdeck.R
import dev.heems.labdeck.ShortcutEntryActivity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.icons.FaviconStore
import dev.heems.labdeck.ui.services.monogramOf

private const val STATIC_COUNT = 2

fun syncFavoriteShortcuts(context: Context, services: List<ServiceEntity>) {
    val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - STATIC_COUNT
    val favorites = services.filter { it.favoriteRank != null || it.favorite }
        .sortedWith(compareBy<ServiceEntity> { it.favoriteRank ?: it.sortOrder }.thenBy { it.name })
        .take(max.coerceAtMost(4).coerceAtLeast(0))
    val shortcuts = favorites.map { service ->
        ShortcutInfoCompat.Builder(context, "svc-${service.id}")
            .setShortLabel(service.name.take(10).ifBlank { "Service" })
            .setLongLabel(service.name.take(25).ifBlank { "Service" })
            .setIcon(shortcutIcon(context, service))
            .setIntent(
                Intent(context, ShortcutEntryActivity::class.java)
                    .setAction(ACTION_OPEN_SERVICE)
                    .putExtra(EXTRA_SERVICE_ID, service.id),
            )
            .setRank(service.favoriteRank ?: service.sortOrder)
            .build()
    }
    runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
}

fun shortcutIcon(context: Context, service: ServiceEntity): IconCompat {
    val file = listOf(FaviconStore.userFile(context, service.id), FaviconStore.faviconFile(context, service.id))
        .firstOrNull { it.isFile && it.length() > 0 }
    if (file != null) {
        val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
        if (bitmap != null) return IconCompat.createWithBitmap(bitmap)
    }
    val size = 108
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(0xFF1C3A34.toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF4F1EA.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 64f
    }
    val letter = monogramOf(service.name)
    val baseline = size / 2f - (paint.descent() + paint.ascent()) / 2f
    canvas.drawText(letter, size / 2f, baseline, paint)
    return IconCompat.createWithBitmap(bitmap)
}

fun disableServiceShortcut(context: Context, id: String) {
    runCatching {
        ShortcutManagerCompat.disableShortcuts(context, listOf("svc-$id"), context.getString(R.string.shortcut_removed))
    }
}
