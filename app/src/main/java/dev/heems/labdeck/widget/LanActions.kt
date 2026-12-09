package dev.heems.labdeck.widget

fun parseMac(raw: String): ByteArray? {
    val hex = raw.trim().lowercase().replace("-", ":").removePrefix("0x")
    val parts = if (":" in hex) hex.split(":") else hex.chunked(2)
    if (parts.size != 6) return null
    if (parts.any { it.length != 2 }) return null
    return parts.map { it.toIntOrNull(16) ?: return null }.map { it.toByte() }.toByteArray()
}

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

data class PauseOutcome(val blocked: Boolean, val called: Boolean, val message: String)

/**
 * Decides with LanGate before any request. The message never includes the credential.
 */
fun pauseAdGuard(
    allowed: Boolean,
    call: (path: String, body: String) -> Unit,
    durationMs: Long,
): PauseOutcome {
    if (!allowed) return PauseOutcome(blocked = true, called = false, message = "That address is not on the LAN.")
    call("/control/protection", """{"enabled":false,"duration":$durationMs}""")
    return PauseOutcome(blocked = false, called = true, message = "Paused")
}
