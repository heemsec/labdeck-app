package dev.heems.labdeck.net

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

fun literalAddress(text: String): InetAddress? {
    val cleaned = text.trim().removePrefix("[").removeSuffix("]")
    val bytes = parseIpv4(cleaned) ?: parseIpv6(cleaned) ?: return null
    return InetAddress.getByAddress(bytes)
}

internal fun isLiteralHost(text: String): Boolean = literalAddress(text) != null

internal fun parseIpv4(text: String): ByteArray? {
    val parts = text.split('.')
    if (parts.size != 4) return null
    val bytes = ByteArray(4)
    parts.forEachIndexed { index, part ->
        if (part.isEmpty() || (part.length > 1 && part.startsWith('0'))) return null
        val value = part.toIntOrNull() ?: return null
        if (value !in 0..255) return null
        bytes[index] = value.toByte()
    }
    return bytes
}

internal fun parseIpv6(text: String): ByteArray? {
    if (!text.contains(':') || !text.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' }) {
        return null
    }
    return try {
        val address = InetAddress.getByName(text)
        if (address is Inet6Address && address.hostAddress?.contains(':') == true) address.address else null
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

internal fun isLanAddress(address: InetAddress): Boolean = when (address) {
    is Inet4Address -> {
        val bytes = address.address
        val first = bytes[0].toInt() and 0xff
        val second = bytes[1].toInt() and 0xff
        first == 10 || (first == 172 && second in 16..31) || (first == 192 && second == 168)
    }
    is Inet6Address -> {
        val first = address.address[0].toInt() and 0xff
        first == 0xfc || first == 0xfd
    }
    else -> false
}
