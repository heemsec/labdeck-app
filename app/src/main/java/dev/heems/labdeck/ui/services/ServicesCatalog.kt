package dev.heems.labdeck.ui.services

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.EvalMode
import dev.heems.labdeck.net.GateDecision
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.HostKey

data class ServiceSection(val title: String, val services: List<ServiceEntity>)

fun serviceHost(url: String): String = HostKey.from(url)?.host ?: url.substringAfter("://").substringBefore('/').substringBefore(':')

fun serviceMatches(service: ServiceEntity, query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    return service.name.contains(needle, ignoreCase = true) ||
        service.groupName.contains(needle, ignoreCase = true) ||
        serviceHost(service.url).contains(needle, ignoreCase = true)
}

fun serviceTags(service: ServiceEntity): List<String> =
    service.tags.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }

fun groupServices(services: List<ServiceEntity>, query: String = ""): List<ServiceSection> {
    val matched = services.filter { serviceMatches(it, query) }
    val favorites = matched.filter { it.favorite || it.favoriteRank != null }
        .sortedWith(compareBy<ServiceEntity> { it.favoriteRank ?: it.sortOrder }.thenBy { it.name.lowercase() })
    val groups = matched.filterNot { it.favorite }
        .groupBy { it.groupName.ifBlank { "Ungrouped" } }
        .toSortedMap(String.CASE_INSENSITIVE_ORDER)
    return buildList {
        if (favorites.isNotEmpty()) add(ServiceSection("Favorites", favorites))
        groups.forEach { (name, rows) ->
            add(ServiceSection(name, rows.sortedBy { it.name.lowercase() }))
        }
    }
}

fun rankServices(services: List<ServiceEntity>, query: String): List<ServiceEntity> {
    val hits = searchServices(services.map {
        SearchService(it.id, it.name, it.groupName, serviceHost(it.url), serviceTags(it), it.favorite, it.lastOpenedAt)
    }, query)
    val byId = services.associateBy { it.id }
    return hits.mapNotNull { byId[it.second] }
}

fun singleMatch(services: List<ServiceEntity>, query: String): ServiceEntity? {
    val matched = services.filter { serviceMatches(it, query) }
    return matched.singleOrNull()
}

fun reorderFavorites(favorites: List<ServiceEntity>, fromId: String, toId: String): List<ServiceEntity> {
    val ordered = favorites.sortedWith(
        compareBy<ServiceEntity> { it.favoriteRank ?: it.sortOrder }.thenBy { it.name.lowercase() },
    ).toMutableList()
    val from = ordered.indexOfFirst { it.id == fromId }
    val to = ordered.indexOfFirst { it.id == toId }
    if (from < 0 || to < 0 || from == to) return ordered
    val moved = ordered.removeAt(from)
    ordered.add(to, moved)
    return ordered.mapIndexed { index, service -> service.copy(favorite = true, favoriteRank = index, sortOrder = index) }
}

fun launcherColumns(widthDp: Int, grid: Boolean): Int {
    if (!grid) return 1
    return when {
        widthDp < 400 -> 3
        widthDp < 600 -> 4
        else -> (widthDp / 120).coerceAtLeast(6)
    }
}

fun launchDecision(gate: LanGate, url: String): GateDecision =
    gate.decide(url, EvalMode.WEBVIEW_PREFLIGHT, asUrl = true)
