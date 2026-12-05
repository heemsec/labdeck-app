package dev.heems.labdeck.net

private val externalShape = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://([^/?#]*)([/?#].*)?$")
private val externalHost = Regex(
    "^(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)*$|^\\[[0-9a-f:.]+\\]$",
    RegexOption.IGNORE_CASE,
)

/** http/https only, with a host, no userinfo, no control characters or backslashes, and at most 2048 characters. */
fun externalOpenAllowed(url: String): Boolean {
    if (url.isEmpty() || url.length > 2048) return false
    if (url.any { it.isWhitespace() || it.code < 32 || it.code == 127 || it == '\\' }) return false
    val match = externalShape.matchEntire(url) ?: return false
    val scheme = match.groupValues[1].lowercase()
    if (scheme != "http" && scheme != "https") return false
    val auth = match.groupValues[2]
    if (auth.isEmpty() || '@' in auth) return false
    val (host, port) = splitAuthority(auth)
    if (port != null && port.toIntOrNull()?.let { it in 1..65535 } != true) return false
    return externalHost.matches(host)
}

private fun splitAuthority(auth: String): Pair<String, String?> {
    if (!auth.contains(':') || auth.endsWith("]")) return auth to null
    val index = auth.lastIndexOf(':')
    return auth.substring(0, index) to auth.substring(index + 1)
}
