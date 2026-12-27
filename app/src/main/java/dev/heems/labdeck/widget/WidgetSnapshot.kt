package dev.heems.labdeck.widget

import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.ServiceEntity

enum class WidgetVerdict { ALL_UP, DEGRADED, DOWN, AWAY, STALE, NOT_SET_UP }

data class WidgetRow(val id: String, val name: String, val status: String, val latencyMs: Long?)

data class WidgetSnapshot(
    val upCount: Int,
    val total: Int,
    val verdict: WidgetVerdict,
    val lastCheckAt: Long?,
    val rows: List<WidgetRow>,
    val stale: Boolean,
) {
    companion object {
        val SAMPLE = WidgetSnapshot(
            upCount = 3,
            total = 4,
            verdict = WidgetVerdict.DEGRADED,
            lastCheckAt = null,
            rows = listOf(
                WidgetRow("sample-nas", "NAS", "UP", 12),
                WidgetRow("sample-dns", "DNS", "DOWN", null),
            ),
            stale = false,
        )
    }
}

fun widgetSnapshot(
    services: List<ServiceEntity>,
    latest: Map<String, CheckResultEntity>,
    pickedIds: List<String>,
    now: Long,
    away: Boolean,
): WidgetSnapshot {
    if (services.isEmpty()) {
        return WidgetSnapshot(0, 0, WidgetVerdict.NOT_SET_UP, null, emptyList(), stale = false)
    }
    val picked = pickedIds.mapNotNull { id -> services.firstOrNull { it.id == id } }
    val rowsSource = if (picked.isNotEmpty()) picked else {
        val favorites = services.filter { it.favorite || it.favoriteRank != null }
        val rest = services.filter { it.favoriteRank == null && !it.favorite }
        (favorites + rest.filter { latest[it.id]?.status == "DOWN" } + rest.filter { latest[it.id]?.status != "DOWN" })
            .take(4)
    }
    val rows = rowsSource.take(4).map { service ->
        val result = latest[service.id]
        WidgetRow(service.id, service.name, result?.status ?: "UNKNOWN", result?.latencyMs)
    }
    val last = latest.values.maxOfOrNull { it.timestamp }
    val stale = last != null && now - last > 30L * 60_000L
    val considered = if (rows.isNotEmpty()) rows else services.map { WidgetRow(it.id, it.name, latest[it.id]?.status ?: "UNKNOWN", null) }
    val up = considered.count { it.status == "UP" || it.status == "SLOW" }
    val down = considered.any { it.status == "DOWN" }
    val verdict = when {
        away -> WidgetVerdict.AWAY
        stale -> WidgetVerdict.STALE
        down -> if (up == 0) WidgetVerdict.DOWN else WidgetVerdict.DEGRADED
        up == 0 -> WidgetVerdict.NOT_SET_UP
        else -> WidgetVerdict.ALL_UP
    }
    return WidgetSnapshot(up, considered.size, verdict, last, rows, stale || away)
}

fun shouldPushWidget(now: Long, lastPushAt: Long, hash: Int, previousHash: Int): Boolean {
    if (hash == previousHash) return false
    return lastPushAt <= 0L || now - lastPushAt >= 60_000L
}

fun tileLabel(permissionGranted: Boolean, configured: Boolean): Pair<Int, String> {
    if (!permissionGranted) return android.service.quicksettings.Tile.STATE_UNAVAILABLE to "Permission needed"
    if (!configured) return android.service.quicksettings.Tile.STATE_INACTIVE to "Open HomeLab Deck"
    return android.service.quicksettings.Tile.STATE_INACTIVE to "Open HomeLab Deck"
}

fun collapseUsesPendingIntent(sdk: Int): Boolean = sdk >= 34

fun widgetIsAway(home: Boolean, vpn: Boolean, permitted: Boolean): Boolean =
    !permitted || (!home && !vpn)

/** 110dp widgets keep the header only. Taller widgets add rows that still fit. */
fun widgetRowBudget(heightDp: Float): Int = when {
    heightDp < 180f -> 0
    heightDp < 220f -> 2
    else -> 4
}
