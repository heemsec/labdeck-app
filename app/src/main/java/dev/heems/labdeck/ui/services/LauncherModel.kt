package dev.heems.labdeck.ui.services

import java.text.Normalizer
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max

data class SearchService(
    val id: String,
    val name: String,
    val group: String,
    val host: String = "",
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false,
    val lastOpened: Long? = null,
)

fun searchNormalize(value: String): String {
    val decomposed = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    val stripped = buildString {
        decomposed.forEach { ch ->
            val type = Character.getType(ch)
            if (type == Character.NON_SPACING_MARK.toInt()) return@forEach
            append(if (type == Character.DECIMAL_DIGIT_NUMBER.toInt() || Character.isLetter(ch)) ch else ' ')
        }
    }
    return stripped.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
}

private fun osa(left: String, right: String): Int {
    val d = Array(left.length + 1) { IntArray(right.length + 1) }
    for (i in left.indices) d[i + 1][0] = i + 1
    for (j in right.indices) d[0][j + 1] = j + 1
    for (i in 1..left.length) {
        for (j in 1..right.length) {
            val cost = if (left[i - 1] == right[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && left[i - 1] == right[j - 2] && left[i - 2] == right[j - 1]) {
                d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
            }
        }
    }
    return d[left.length][right.length]
}

private fun subseqSpan(token: String, field: String): Int? {
    var best: Int? = null
    for (start in field.indices) {
        if (field[start] != token[0] || (start > 0 && field[start - 1] != ' ')) continue
        var i = start
        var j = 0
        while (i < field.length && j < token.length) {
            if (field[i] == token[j]) j++
            i++
        }
        if (j == token.length) best = best?.let { minOf(it, i - start) } ?: (i - start)
    }
    return best
}

private fun tier(token: String, field: String): Int {
    if (token.isEmpty() || field.isEmpty()) return 0
    val words = field.split(' ')
    if (field == token) return 100
    if (field.startsWith(token)) return 90
    if (words.any { it.startsWith(token) }) return 80
    if (token.length >= 2 && token in field) return 60
    if (token.length >= 5 && words.any { it.length >= token.length && osa(token, it.take(token.length)) <= 1 }) return 40
    if (token.length >= 3) {
        val span = subseqSpan(token, field) ?: return 0
        if (span <= 2 * token.length) return 30
        if (span <= 3 * token.length) return 20
    }
    return 0
}

fun searchServices(services: List<SearchService>, query: String): List<Pair<Double, String>> {
    val tokens = searchNormalize(query).split(' ').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    val hits = services.mapNotNull { service ->
        val scores = tokens.map { token ->
            maxOf(
                tier(token, searchNormalize(service.name)) * 1.0,
                service.tags.maxOfOrNull { tier(token, searchNormalize(it)) * 0.85 } ?: 0.0,
                tier(token, searchNormalize(service.group)) * 0.6,
                tier(token, searchNormalize(service.host)) * 0.55,
            )
        }
        if (scores.all { it > 0 }) round2(scores.average()) to service else null
    }.sortedWith(compareByDescending<Pair<Double, SearchService>> { it.first }
        .thenBy { !it.second.favorite }
        .thenByDescending { it.second.lastOpened ?: -1L }
        .thenBy { it.second.name.lowercase(Locale.ROOT) }
        .thenBy { it.second.id })
    return hits.map { it.first to it.second.id }
}

fun effectiveMode(mode: String, fontScale: Double): String {
    if (fontScale >= 1.5) return "LIST"
    if (mode == "AUTO") return if (fontScale >= 1.3) "LIST" else "GRID"
    return mode
}

fun gridLayout(paneWidthDp: Double, fontScale: Double = 1.0, mode: String = "AUTO"): Map<String, Any> {
    val kind = effectiveMode(mode, fontScale)
    val pad = if (paneWidthDp < 600) 16 else 20
    val gap = if (kind == "DENSE") 8 else 12
    val min = when (kind) { "DENSE" -> 72; "LIST" -> 280; else -> 136 }
    val usable = paneWidthDp - 2 * pad
    val cols = max(1, ((usable + gap) / (min + gap)).toInt())
    val cell = (usable - gap * (cols - 1)) / cols
    val height = when (kind) { "DENSE" -> 84; "LIST" -> 64; else -> 128 }
    return mapOf("kind" to kind, "columns" to cols, "cellWidthDp" to round1(cell), "tileHeightDp" to height, "padDp" to pad, "gapDp" to gap)
}

fun paneLayout(width: Double, height: Double, tabletop: Boolean = false): Map<String, Any> {
    val bar = width < 600 || height < 480 || tabletop
    val rail = if (bar) 0 else 80
    val two = width >= 800 && height >= 480 && !tabletop
    return if (two) {
        val list = dev.heems.labdeck.ui.panes.balancedListWidth(width, rail.toDouble(), 24.0)
        mapOf("twoPane" to true, "nav" to "RAIL", "launcherPaneDp" to list, "detailPaneDp" to round1(width - rail - 24 - list))
    } else {
        mapOf("twoPane" to false, "nav" to if (bar) "BAR" else "RAIL", "launcherPaneDp" to round1(width - rail), "detailPaneDp" to 0.0)
    }
}

fun monogramOf(name: String): String {
    for (ch in name) {
        val type = Character.getType(ch)
        if (type == Character.UPPERCASE_LETTER.toInt() || type == Character.LOWERCASE_LETTER.toInt() ||
            type == Character.TITLECASE_LETTER.toInt() || type == Character.MODIFIER_LETTER.toInt() ||
            type == Character.OTHER_LETTER.toInt() || type == Character.DECIMAL_DIGIT_NUMBER.toInt()
        ) {
            return ch.uppercase(Locale.ROOT).first().toString()
        }
    }
    return "•"
}

fun iconSource(
    userIcon: Boolean,
    iconKey: String?,
    iconMap: Map<String, Boolean>,
    integration: String,
    faviconPresent: Boolean,
    faviconHostMatches: Boolean,
    name: String,
): String {
    if (iconKey == "@monogram") return if (userIcon) "USER" else "MONOGRAM"
    if (userIcon) return "USER"
    val faviconOk = faviconPresent && faviconHostMatches
    if (iconKey == "@favicon") return if (faviconOk) "FAVICON" else autoBundled(name, integration, iconMap) ?: "MONOGRAM"
    if (iconKey != null && iconMap[iconKey] == true) return "BUNDLED:$iconKey"
    return autoBundled(name, integration, iconMap) ?: if (faviconOk) "FAVICON" else "MONOGRAM"
}

private fun autoBundled(name: String, integration: String, iconMap: Map<String, Boolean>): String? {
    val implied = mapOf(
        "HOME_ASSISTANT" to "home-assistant",
        "PROXMOX" to "proxmox",
        "ADGUARD" to "adguard-home",
        "UPTIME_KUMA" to "uptime-kuma",
        "NPM" to "nginx-proxy-manager",
    )[integration]
    if (implied != null && iconMap[implied] == true) return "BUNDLED:$implied"
    val normalized = searchNormalize(name).replace(' ', '-')
    if (normalized.isNotEmpty() && iconMap[normalized] == true) return "BUNDLED:$normalized"
    return null
}

fun freshnessOf(ageMs: Long?): String = when {
    ageMs == null -> "UNKNOWN"
    ageMs <= 120_000 -> "LIVE"
    ageMs <= 1_800_000 -> "RECENT"
    else -> "STALE"
}

fun selectShortcuts(favorites: List<Pair<String, Int>>, maxCount: Int, staticCount: Int): List<Pair<String, Int>> {
    val n = minOf(4, maxOf(0, maxCount - staticCount))
    return favorites.sortedWith(compareBy<Pair<String, Int>> { it.second }.thenBy { it.first }).take(n).mapIndexed { index, item -> item.first to index }
}

fun widgetSelect(services: List<WidgetService>, count: Int): List<String> {
    val favorites = services.filter { it.favoriteRank != null }.sortedWith(compareBy<WidgetService> { it.favoriteRank }.thenBy { it.id })
    val rest = services.filter { it.favoriteRank == null }
    val down = rest.filter { it.status == "DOWN" }.sortedWith(compareBy<WidgetService> { it.sortOrder }.thenBy { it.id })
    val other = rest.filter { it.status != "DOWN" }.sortedWith(compareBy<WidgetService> { it.sortOrder }.thenBy { it.id })
    return (favorites + down + other).take(count).map { it.id }
}

data class WidgetService(val id: String, val favoriteRank: Int?, val status: String, val sortOrder: Int)

private fun round1(value: Double) = floor(value * 10.0 + 0.5) / 10.0
private fun round2(value: Double) = floor(value * 100.0 + 0.5) / 100.0
