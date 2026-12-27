package dev.heems.labdeck.tools

import dev.heems.labdeck.net.LanGate

sealed interface ToolTarget {
    data class Ok(val input: String, val host: String, val connectIps: List<String>) : ToolTarget
    data class Blocked(val reasonCode: String) : ToolTarget
}

/** Normalize, then LanGate. Callers connect only to the addresses already returned. */
class ToolGate(private val gate: LanGate) {
    fun vet(raw: String): ToolTarget {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return ToolTarget.Blocked("EMPTY")
        val decision = gate.decide(trimmed, asUrl = "://" in trimmed)
        if (!decision.allowed) return ToolTarget.Blocked(decision.reasonCode.name)
        return ToolTarget.Ok(trimmed, decision.host, decision.connectIps)
    }
}

class ToolLimiter(private val nowMs: () -> Long) {
    private val nextAllowed = mutableMapOf<String, Long>()

    fun allow(tool: String, gapMs: Long): Boolean {
        val now = nowMs()
        if (now < (nextAllowed[tool] ?: 0L)) return false
        nextAllowed[tool] = now + gapMs
        return true
    }
}

fun scanHosts(ip: String, prefix: Int): List<String> {
    val parts = ip.split('.').mapNotNull { it.toIntOrNull() }
    if (parts.size != 4 || parts.any { it !in 0..255 } || prefix !in 8..32) return emptyList()
    val width = if (prefix < 24) 24 else prefix
    val host = parts.fold(0) { acc, octet -> (acc shl 8) or octet }
    val mask = if (width == 32) -1 else (-1 shl (32 - width))
    val network = host and mask
    val count = 1 shl (32 - width)
    if (count > 256) return emptyList()
    val last = if (count == 1) 1 else count - 1
    val first = if (count == 1) 0 else 1
    return (first until last).map { offset ->
        val value = network + offset
        "${(value ushr 24) and 255}.${(value ushr 16) and 255}.${(value ushr 8) and 255}.${value and 255}"
    }
}

fun directedBroadcast(ip: String, prefix: Int): String? {
    val parts = ip.split('.').mapNotNull { it.toIntOrNull() }
    if (parts.size != 4 || parts.any { it !in 0..255 } || prefix !in 0..32) return null
    val host = parts.fold(0) { acc, octet -> (acc shl 8) or octet }
    val mask = if (prefix == 0) 0 else (-1 shl (32 - prefix))
    val broadcast = host or mask.inv()
    return "${(broadcast ushr 24) and 255}.${(broadcast ushr 16) and 255}.${(broadcast ushr 8) and 255}.${broadcast and 255}"
}

fun parsePorts(raw: String): List<Int>? {
    val ports = mutableListOf<Int>()
    raw.split(',', ' ').filter { it.isNotBlank() }.forEach { piece ->
        if ('-' in piece) {
            val ends = piece.split('-')
            if (ends.size != 2) return null
            val start = ends[0].toIntOrNull() ?: return null
            val end = ends[1].toIntOrNull() ?: return null
            if (start !in 1..65535 || end !in 1..65535 || end < start || end - start > 63) return null
            ports += start..end
        } else {
            val port = piece.toIntOrNull() ?: return null
            if (port !in 1..65535) return null
            ports += port
        }
    }
    if (ports.isEmpty() || ports.size > 64) return null
    return ports.distinct()
}

fun icmpEcho(sequence: Int, cookie: ByteArray): ByteArray {
    val packet = ByteArray(8 + cookie.size)
    packet[0] = 8
    packet[6] = (sequence ushr 8).toByte()
    packet[7] = sequence.toByte()
    cookie.copyInto(packet, 8)
    return packet
}

fun icmpEchoMatches(reply: ByteArray, sequence: Int, cookie: ByteArray): Boolean {
    if (reply.size < 8 + cookie.size) return false
    val type = reply[0].toInt() and 0xff
    if (type != 0 && type != 8) return false
    val seq = ((reply[6].toInt() and 0xff) shl 8) or (reply[7].toInt() and 0xff)
    if (seq != sequence) return false
    return reply.copyOfRange(8, 8 + cookie.size).contentEquals(cookie)
}
