package dev.heems.labdeck.data

/** Host, port, reason and source only. Full URLs and credentials are dropped. */
object BlockedLog {
    const val MAX_ROWS = 5_000
    const val RETAIN_MS = 30L * 24 * 60 * 60 * 1000

    fun hostOnly(raw: String): String? {
        val original = raw.trim()
        if (original.isEmpty() || original.any { it.isWhitespace() }) return null
        val withoutScheme = if ("://" in original) original.substringAfter("://") else original
        val withoutUser = withoutScheme.substringAfter('@')
        val trimmed = withoutUser.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = if (trimmed.startsWith("[")) trimmed.substringAfter('[').substringBefore(']') else trimmed.substringBefore(':')
        if (host.isEmpty() || host.length > 253 || "@" in host) return null
        return host
    }

    fun retain(rows: List<BlockedRequestEntity>, nowMs: Long): List<BlockedRequestEntity> =
        rows.filter { nowMs - it.timestamp <= RETAIN_MS }
            .sortedByDescending { it.timestamp }
            .take(MAX_ROWS)
}
