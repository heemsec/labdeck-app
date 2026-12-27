package dev.heems.labdeck.widget

fun parseMac(raw: String): ByteArray? {
    var text = raw.trim()
    if (text.length >= 2 && (text.startsWith("0x") || text.startsWith("0X"))) {
        if (':' in text || '-' in text) return null
        text = text.substring(2)
    }
    if (text.isEmpty()) return null
    val colon = ':' in text
    val dash = '-' in text
    if (colon && dash) return null
    val parts = when {
        colon -> text.split(':')
        dash -> text.split('-')
        else -> if (text.length == 12) text.chunked(2) else return null
    }
    if (parts.size != 6 || parts.any { part -> part.length != 2 || part.any { it !in "0123456789abcdefABCDEF" } }) return null
    return parts.map { it.toInt(16).toByte() }.toByteArray()
}

fun normalizedMac(raw: String): String? =
    parseMac(raw)?.joinToString(":") { "%02x".format(it.toInt() and 0xff) }

fun magicPacket(mac: ByteArray): ByteArray {
    require(mac.size == 6)
    val packet = ByteArray(6 + 16 * 6)
    for (i in 0 until 6) packet[i] = 0xFF.toByte()
    for (copy in 0 until 16) {
        mac.copyInto(packet, destinationOffset = 6 + copy * 6)
    }
    return packet
}

fun validateWake(mac: String, broadcast: String, port: String): String? {
    if (parseMac(mac) == null) return "Use a 6-byte MAC address."
    val host = broadcast.trim()
    if (host.isEmpty() || host.any { it.isWhitespace() } || host.length > 64) return "Use a LAN broadcast address."
    val parsed = port.trim().toIntOrNull()
    if (parsed == null || parsed !in 1..65535) return "Port must be from 1 to 65535."
    return null
}

fun wakeTileState(configured: Boolean, permissionGranted: Boolean): Pair<Int, String> {
    if (!configured) return android.service.quicksettings.Tile.STATE_UNAVAILABLE to "Not set up"
    if (!permissionGranted) return android.service.quicksettings.Tile.STATE_UNAVAILABLE to "Permission needed"
    return android.service.quicksettings.Tile.STATE_INACTIVE to "Tap to wake"
}

fun pauseTileState(adGuardAdded: Boolean, credentialsSaved: Boolean, permissionGranted: Boolean): Pair<Int, String> {
    if (!adGuardAdded || !credentialsSaved) return android.service.quicksettings.Tile.STATE_UNAVAILABLE to "Not set up"
    if (!permissionGranted) return android.service.quicksettings.Tile.STATE_UNAVAILABLE to "Permission needed"
    return android.service.quicksettings.Tile.STATE_INACTIVE to "Tap to pause"
}

data class WakeDevice(val id: String, val name: String, val mac: String, val broadcast: String, val port: Int)

fun encodeWakeDevices(devices: List<WakeDevice>): String =
    devices.joinToString("\n") { "${it.id}\t${it.name.replace('\t', ' ')}\t${it.mac}\t${it.broadcast}\t${it.port}" }

fun decodeWakeDevices(raw: String): List<WakeDevice> = raw.lineSequence().mapNotNull { line ->
    val parts = line.split('\t')
    if (parts.size != 5) return@mapNotNull null
    val port = parts[4].toIntOrNull() ?: return@mapNotNull null
    WakeDevice(parts[0], parts[1], parts[2], parts[3], port)
}.toList()

fun selectedWakeDevice(raw: String, selectedId: String): WakeDevice? =
    decodeWakeDevices(raw).firstOrNull { it.id == selectedId }

/** Uses only an address LanGate already returned. A hostname is not looked up again. */
fun pinnedWakeAddress(connectIps: List<String>): java.net.InetAddress? =
    connectIps.firstNotNullOfOrNull { dev.heems.labdeck.net.literalAddress(it) }

fun pauseMessage(code: Int): String = when (code) {
    in 200..299 -> "Paused"
    401, 403 -> "Check the saved login"
    else -> "Couldn't pause the ad blocker"
}

sealed class CleartextLogin {
    data object Encrypted : CleartextLogin()
    data class Warn(val text: String) : CleartextLogin()
    data class Refuse(val text: String) : CleartextLogin()
}

/** True when this exact origin is already opted in for a plain HTTP login. */
fun httpLoginOptedIn(allowlist: Set<String>, origin: String?): Boolean =
    origin != null && origin in allowlist

/** The allowlist the Pause setup screen checks. The checkbox adds or removes this origin. */
fun pauseLoginAllowlist(saved: Set<String>, origin: String?, allowHttp: Boolean): Set<String> {
    if (origin == null) return saved
    return if (allowHttp) saved + origin else saved - origin
}

/**
 * The saved plain-HTTP origin to remove. Delete passes a null next URL.
 * A URL edit removes the old origin only when the scheme, host, or port changed.
 */
fun cleartextOriginToForget(previousUrl: String, nextUrl: String?): String? {
    val previous = loginOrigin(previousUrl)?.takeIf { it.startsWith("http://") } ?: return null
    if (nextUrl != null && loginOrigin(nextUrl) == previous) return null
    return previous
}

fun loginOrigin(url: String): String? {
    val trimmed = url.trim()
    val scheme = trimmed.substringBefore("://", "").lowercase()
    if (scheme != "http" && scheme != "https") return null
    val key = dev.heems.labdeck.net.tls.HostKey.from(trimmed) ?: return null
    return "$scheme://${key.host}:${key.port}"
}

fun encodeAdGuardLogin(origin: String, user: String, pass: String): String = "$origin\n$user\n$pass"

/** A secret that may be sent only to the origin it was saved for. */
fun encodeOriginSecret(origin: String, secret: String): String = "$origin\n$secret"

fun originSecretFor(stored: String, url: String): String? {
    val origin = loginOrigin(url) ?: return null
    val split = stored.indexOf('\n')
    if (split <= 0 || stored.substring(0, split) != origin) return null
    return stored.substring(split + 1).ifBlank { null }
}

/** Null when the saved login may be sent. Otherwise the tile message, and nothing is sent. */
fun savedLoginDecision(stored: String, url: String, allowlist: Set<String>, lanAllowed: Boolean): String? {
    if (adGuardLoginFor(stored, url) == null) return "Check the saved login"
    if (cleartextLogin(url, allowlist, lanAllowed) is CleartextLogin.Refuse) return "Check the saved login"
    return null
}

fun adGuardLoginFor(stored: String, url: String): Pair<String, String>? {
    val origin = loginOrigin(url) ?: return null
    val parts = stored.split('\n', limit = 3)
    if (parts.size < 3 || parts[0] != origin) return null
    return parts[1] to parts[2]
}

/**
 * Plain http is refused unless this exact `http://host:port` was opted in.
 * A public address is refused even if it is on that list. A LAN address without the opt-in is also refused.
 */
fun cleartextLogin(url: String, allowlist: Set<String>, lanAllowed: Boolean): CleartextLogin {
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://")) return CleartextLogin.Encrypted
    if (!lanAllowed) return CleartextLogin.Refuse("Plain http to a public address is not allowed.")
    val origin = loginOrigin(trimmed) ?: return CleartextLogin.Refuse("Use an https address for this login.")
    return if (origin in allowlist) {
        CleartextLogin.Warn("This password is sent without encryption.")
    } else {
        CleartextLogin.Refuse("Plain http is off for this service. Turn on Allow plain HTTP login for this service to send it.")
    }
}

fun protectionJson(enabled: Boolean, durationMs: Long): String =
    if (enabled) """{"enabled":true}""" else """{"enabled":false,"duration":$durationMs}"""

data class PauseOutcome(val blocked: Boolean, val called: Boolean, val message: String)

/**
 * Decides with LanGate before any request. The message never includes the credential.
 */
fun pauseAdGuard(
    allowed: Boolean,
    call: (path: String, body: String) -> String,
    durationMs: Long,
): PauseOutcome {
    if (!allowed) return PauseOutcome(blocked = true, called = false, message = "That address is not on the LAN.")
    val message = call("/control/protection", protectionJson(enabled = false, durationMs))
    return PauseOutcome(blocked = false, called = message == "Paused", message = message)
}
