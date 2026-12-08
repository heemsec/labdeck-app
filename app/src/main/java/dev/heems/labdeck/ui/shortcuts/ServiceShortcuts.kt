package dev.heems.labdeck.ui.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.heems.labdeck.R
import dev.heems.labdeck.ShortcutEntryActivity
import dev.heems.labdeck.data.ServiceEntity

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
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_dns))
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

fun disableServiceShortcut(context: Context, id: String) {
    runCatching {
        ShortcutManagerCompat.disableShortcuts(context, listOf("svc-$id"), context.getString(R.string.shortcut_removed))
    }
}
