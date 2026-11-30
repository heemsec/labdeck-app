package dev.heems.labdeck.net.tls

import java.security.cert.X509Certificate
import java.util.Date

data class ObservedCert(
    val certSha256: String,
    val spkiSha256: String,
    val subject: String,
    val issuer: String,
    val sans: List<String>,
    val notBefore: Long,
    val notAfter: Long,
    val selfSigned: Boolean,
    val der: ByteArray,
) {
    fun currentlyValid(now: Long): Boolean = now in notBefore..notAfter
}

fun X509Certificate.toObserved(): ObservedCert {
    val names = subjectAlternativeNames.orEmpty().mapNotNull { entry ->
        val value = entry.getOrNull(1) ?: return@mapNotNull null
        when (value) {
            is String -> value
            is ByteArray -> runCatching { java.net.InetAddress.getByAddress(value).hostAddress }.getOrNull()
            else -> value.toString()
        }
    }
    return ObservedCert(
        certSha256 = sha256Hex(encoded),
        spkiSha256 = sha256Hex(publicKey.encoded),
        subject = subjectX500Principal.name,
        issuer = issuerX500Principal.name,
        sans = names,
        notBefore = notBefore.time,
        notAfter = notAfter.time,
        selfSigned = subjectX500Principal == issuerX500Principal && runCatching { verify(publicKey) }.isSuccess,
        der = encoded,
    )
}

fun loadCertificate(bytes: ByteArray): X509Certificate {
    val text = bytes.toString(Charsets.ISO_8859_1)
    val der = if (text.contains("BEGIN CERTIFICATE")) {
        val body = text.substringAfter("BEGIN CERTIFICATE-----").substringBefore("-----END CERTIFICATE")
            .replace("\\s".toRegex(), "")
        java.util.Base64.getDecoder().decode(body)
    } else {
        bytes
    }
    return java.security.cert.CertificateFactory.getInstance("X.509")
        .generateCertificate(der.inputStream()) as X509Certificate
}

fun loadCertificates(bytes: ByteArray): List<X509Certificate> {
    val text = bytes.toString(Charsets.ISO_8859_1)
    if (!text.contains("BEGIN CERTIFICATE")) return listOf(loadCertificate(bytes))
    return Regex("-----BEGIN CERTIFICATE-----(.+?)-----END CERTIFICATE-----", RegexOption.DOT_MATCHES_ALL)
        .findAll(text)
        .map { match ->
            val body = match.groupValues[1].replace("\\s".toRegex(), "")
            loadCertificate(java.util.Base64.getDecoder().decode(body))
        }
        .toList()
}

fun X509Certificate.isCurrentlyValid(now: Long): Boolean = Date(now).let { nowDate ->
    !nowDate.before(notBefore) && !nowDate.after(notAfter)
}
