package dev.heems.labdeck.net.tls

import java.security.MessageDigest

fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it) }

fun sha256Bytes(hex: String): ByteArray {
    val clean = hex.replace(":", "").replace("\\s".toRegex(), "")
    return ByteArray(clean.length / 2) { index ->
        clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

fun digestsEqual(leftHex: String?, rightHex: String?): Boolean {
    if (leftHex.isNullOrBlank() || rightHex.isNullOrBlank()) return false
    return MessageDigest.isEqual(sha256Bytes(leftHex), sha256Bytes(rightHex))
}

/** 32 colon-separated byte pairs, four lines of eight. */
fun blockedLogFields(host: String, port: Int, reasonCode: String, source: String): List<String> {
    val clean = host.substringBefore('/').substringBefore('?').substringBefore('#')
    return listOf(clean, port.toString(), reasonCode, source)
}

fun formatFingerprint(hex: String): String {
    val pairs = hex.replace(":", "").uppercase().chunked(2)
    check(pairs.size == 32) { "SHA-256 fingerprint must be 32 bytes" }
    return pairs.chunked(8).joinToString("\n") { line -> line.joinToString(":") }
}
