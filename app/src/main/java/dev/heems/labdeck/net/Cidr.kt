package dev.heems.labdeck.net

import java.net.InetAddress

data class Cidr(
    val network: InetAddress,
    val prefix: Int,
) {
    fun contains(address: InetAddress): Boolean {
        val left = address.address
        val right = network.address
        if (left.size != right.size) return false
        val width = left.size * 8
        if (prefix !in 0..width) return false
        var remaining = prefix
        var index = 0
        while (remaining >= 8) {
            if (left[index] != right[index]) return false
            index += 1
            remaining -= 8
        }
        if (remaining == 0) return true
        val mask = (0xff shl (8 - remaining)) and 0xff
        return (left[index].toInt() and mask) == (right[index].toInt() and mask)
    }

    fun overlaps(other: Cidr): Boolean {
        val left = network.address
        val right = other.network.address
        if (left.size != right.size) return false
        return prefixEquals(left, right, minOf(prefix, other.prefix))
    }

    fun isSubnetOf(other: Cidr): Boolean {
        val left = network.address
        val right = other.network.address
        if (left.size != right.size || prefix < other.prefix) return false
        return prefixEquals(left, right, other.prefix)
    }

    fun sameNetwork(other: Cidr): Boolean {
        val left = network.address
        val right = other.network.address
        return left.size == right.size && prefix == other.prefix && prefixEquals(left, right, prefix)
    }

    fun canonicalText(): String {
        val bytes = masked()
        val body = if (bytes.size == 4) {
            bytes.joinToString(".") { (it.toInt() and 0xff).toString() }
        } else {
            compressIpv6(bytes)
        }
        return "$body/$prefix"
    }

    private fun masked(): ByteArray {
        val bytes = network.address.copyOf()
        var bits = prefix
        var index = 0
        while (bits >= 8 && index < bytes.size) {
            index += 1
            bits -= 8
        }
        if (bits > 0 && index < bytes.size) {
            val mask = (0xff shl (8 - bits)) and 0xff
            bytes[index] = (bytes[index].toInt() and mask).toByte()
            index += 1
        }
        while (index < bytes.size) {
            bytes[index] = 0
            index += 1
        }
        return bytes
    }

    companion object {
        fun parse(text: String): Cidr? {
            val trimmed = text.trim()
            val slash = trimmed.lastIndexOf('/')
            if (slash <= 0 || slash == trimmed.lastIndex) return null
            val address = literalAddress(trimmed.substring(0, slash)) ?: return null
            val prefix = trimmed.substring(slash + 1).toIntOrNull() ?: return null
            val width = address.address.size * 8
            if (prefix !in 0..width) return null
            return Cidr(address, prefix)
        }
    }
}

private fun prefixEquals(left: ByteArray, right: ByteArray, prefix: Int): Boolean {
    var bits = prefix
    var index = 0
    while (bits >= 8) {
        if (left[index] != right[index]) return false
        index += 1
        bits -= 8
    }
    if (bits == 0) return true
    val mask = (0xff shl (8 - bits)) and 0xff
    return (left[index].toInt() and mask) == (right[index].toInt() and mask)
}

internal fun compressIpv6(bytes: ByteArray): String {
    val groups = IntArray(8) { index ->
        ((bytes[index * 2].toInt() and 0xff) shl 8) or (bytes[index * 2 + 1].toInt() and 0xff)
    }
    var bestStart = -1
    var bestLength = 0
    var index = 0
    while (index < 8) {
        if (groups[index] == 0) {
            val start = index
            while (index < 8 && groups[index] == 0) index += 1
            val length = index - start
            if (length > bestLength) {
                bestStart = start
                bestLength = length
            }
        } else {
            index += 1
        }
    }
    if (bestLength < 2) bestStart = -1
    if (bestLength == 8) return "::"
    val parts = mutableListOf<String>()
    index = 0
    while (index < 8) {
        if (index == bestStart) {
            parts += ""
            if (bestStart == 0) parts += ""
            index += bestLength
            if (index >= 8 && bestStart != 0) parts += ""
        } else {
            parts += groups[index].toString(16)
            index += 1
        }
    }
    return parts.joinToString(":")
}
