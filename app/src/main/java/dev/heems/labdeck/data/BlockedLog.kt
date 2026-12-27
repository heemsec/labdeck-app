package dev.heems.labdeck.data

/** Host, port, reason and source only. Full URLs and credentials are dropped. */
object BlockedLog {
    const val MAX_ROWS = 5_000
    const val RETAIN_MS = 30L * 24 * 60 * 60 * 1000

    fun hostOnly(raw: String): String? {
        val original = raw.trim()
        if (original.isEmpty() || "://" in original || "@" in original || original.any { it.isWhitespace() }) return null
        val trimmed = original.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = trimmed.substringBefore(':').trim('[', ']')
        if (host.isEmpty() || host.length > 253) return null
        return host
    }

    fun retain(rows: List<BlockedRequestEntity>, nowMs: Long): List<BlockedRequestEntity> =
        rows.filter { nowMs - it.timestamp <= RETAIN_MS }
            .sortedByDescending { it.timestamp }
            .take(MAX_ROWS)
}
