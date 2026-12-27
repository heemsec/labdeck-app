package dev.heems.labdeck.crash

data class ParsedDsn(val raw: String, val host: String, val projectId: String)

/** The only public host crash reports may use. HTTPS, US ingest, no other region. */
object CrashEgress {
    private val dsn = Regex("""https://[0-9a-f]{16,64}@o[0-9]{1,12}\.ingest\.us\.sentry\.io/[0-9]{1,12}""")

    fun parseDsn(value: String?): ParsedDsn? {
        val raw = value?.trim().orEmpty()
        if (!dsn.matches(raw)) return null
        val host = raw.substringAfter('@').substringBefore('/')
        return ParsedDsn(raw, host, raw.substringAfterLast('/'))
    }
}
