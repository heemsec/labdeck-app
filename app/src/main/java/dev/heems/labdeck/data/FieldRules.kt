package dev.heems.labdeck.data

import dev.heems.labdeck.net.ConfigResult
import dev.heems.labdeck.net.normalizeServiceUrl

data class FieldIssue(val field: String, val message: String)

private val TAG = Regex("^[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]{0,31}$")

fun validateServiceFields(name: String, url: String, tags: String, timeoutMs: String, slowMs: String): List<FieldIssue> {
    val issues = mutableListOf<FieldIssue>()
    val trimmedName = name.trim()
    if (trimmedName.isEmpty() || trimmedName.length > 80 || trimmedName.any { it.isISOControl() }) {
        issues += FieldIssue("name", "Use a name of 1 to 80 characters.")
    }
    val edited = normalizeServiceUrl(url)
    val scheme = edited.normalized?.substringBefore("://")?.lowercase()
    if (edited.result == ConfigResult.INVALID || edited.normalized.isNullOrBlank() || scheme !in setOf("http", "https")) {
        issues += FieldIssue("url", "Use an http or https address on your network.")
    } else {
        val normalized = edited.normalized
        if (normalized.length > 2048 || normalized.any { it.isISOControl() || it == '\\' }) {
            issues += FieldIssue("url", "That address is not usable.")
        }
        val port = portOf(normalized)
        if (port != null && port !in 1..65535) issues += FieldIssue("url", "Port must be from 1 to 65535.")
    }
    parseTags(tags)?.let { issues += FieldIssue("tags", it) }
    val timeout = timeoutMs.trim().toLongOrNull()
    if (timeout == null || timeout !in 200L..60_000L) issues += FieldIssue("timeout", "Timeout must be from 200 to 60000 ms.")
    val slow = slowMs.trim().toLongOrNull()
    if (slow == null || slow !in 50L..60_000L) issues += FieldIssue("slow", "Slow threshold must be from 50 to 60000 ms.")
    return issues
}

fun parseTags(raw: String): String? {
    val tags = raw.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    if (tags.size > 12) return "Use at most 12 tags."
    if (tags.any { !TAG.matches(it) }) return "Tags use letters, numbers, spaces, dots, or dashes."
    return null
}

/** Equal bounds mean quiet hours are off. Out-of-range values are rejected. */
fun quietHoursIssue(start: Int?, end: Int?): String? {
    if (start == null && end == null) return null
    if (start == null || end == null) return "Set both quiet hours, or clear them."
    if (start !in 0..1439 || end !in 0..1439) return "Quiet hours must be a time of day."
    if (start == end) return null
    return null
}

fun validateProbeHost(raw: String): String? {
    val host = raw.trim()
    if (host.isEmpty()) return null
    if (host.length > 253 || host.any { it.isISOControl() || it.isWhitespace() || it == '/' || it == '\\' }) {
        return "Use a host name, not a full address."
    }
    if ("://" in host) return "Use a host name, not a full address."
    return null
}

private fun portOf(url: String): Int? {
    val after = url.substringAfter("://", "")
    val host = after.substringBefore('/')
    if (host.startsWith("[")) {
        val end = host.indexOf(']')
        if (end < 0 || end + 1 >= host.length || host[end + 1] != ':') return null
        return host.substring(end + 2).toIntOrNull()
    }
    val colon = host.lastIndexOf(':')
    if (colon < 0) return null
    return host.substring(colon + 1).toIntOrNull()
}
