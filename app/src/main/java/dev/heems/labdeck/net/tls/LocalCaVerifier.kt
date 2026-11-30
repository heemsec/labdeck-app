package dev.heems.labdeck.net.tls

import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.HttpsURLConnection

sealed interface LocalCaResult {
    data class Ok(val anchor: X509Certificate) : LocalCaResult
    data object NoCa : LocalCaResult
    data object NotIssuedByImportedCa : LocalCaResult
    data object Expired : LocalCaResult
    data object NameMismatch : LocalCaResult
    data class Invalid(val message: String?) : LocalCaResult
}

class LocalCaVerifier(
    private val roots: () -> List<X509Certificate>,
    private val intermediates: () -> List<X509Certificate>,
    private val clock: () -> Long,
) {
    fun verify(chain: List<X509Certificate>, host: String): LocalCaResult {
        val anchors = roots().map { TrustAnchor(it, null) }.toSet()
        if (anchors.isEmpty()) return LocalCaResult.NoCa
        val leaf = chain.first()
        if (leaf.extendedKeyUsage?.let { it.isNotEmpty() && "1.3.6.1.5.5.7.3.1" !in it && "2.5.29.37.0" !in it } == true) {
            return LocalCaResult.Invalid("extended key usage is not serverAuth")
        }
        val pool = chain.drop(1) + intermediates()
        val path = buildPath(leaf, pool, anchors) ?: return LocalCaResult.NotIssuedByImportedCa
        val params = PKIXParameters(anchors).apply {
            isRevocationEnabled = false
            date = Date(clock())
        }
        return try {
            CertPathValidator.getInstance("PKIX").validate(
                CertificateFactory.getInstance("X.509").generateCertPath(path),
                params,
            )
            val anchor = anchors.first { signedBy(path.last(), it.trustedCert) }.trustedCert
            if (hostnameMatches(leaf, host)) LocalCaResult.Ok(anchor) else LocalCaResult.NameMismatch
        } catch (error: Exception) {
            if (error.isExpiry()) LocalCaResult.Expired else LocalCaResult.Invalid(error.message)
        }
    }

    private fun buildPath(
        leaf: X509Certificate,
        pool: List<X509Certificate>,
        anchors: Set<TrustAnchor>,
    ): List<X509Certificate>? {
        val path = mutableListOf(leaf)
        var current = leaf
        repeat(4) {
            if (anchors.any { signedBy(current, it.trustedCert) }) return path
            val next = pool.firstOrNull { candidate ->
                candidate != current &&
                    candidate.subjectX500Principal == current.issuerX500Principal &&
                    signedBy(current, candidate)
            } ?: return null
            path += next
            current = next
        }
        return if (anchors.any { signedBy(current, it.trustedCert) }) path else null
    }
}

internal fun signedBy(child: X509Certificate, parent: X509Certificate): Boolean =
    try {
        child.verify(parent.publicKey)
        true
    } catch (_: Exception) {
        false
    }

internal fun hostnameMatches(cert: X509Certificate, host: String): Boolean {
    val names = cert.subjectAlternativeNames.orEmpty()
    if (names.isEmpty()) return false
    val wanted = host.trim().lowercase()
    return names.any { entry ->
        val type = entry[0] as? Int ?: return@any false
        val value = entry[1]
        when (type) {
            2 -> value is String && value.equals(wanted, ignoreCase = true)
            7 -> when (value) {
                is String -> value.equals(wanted, ignoreCase = true)
                is ByteArray -> java.net.InetAddress.getByAddress(value).hostAddress.equals(wanted, ignoreCase = true)
                else -> false
            }
            else -> false
        }
    }
}

private fun Exception.isExpiry(): Boolean {
    val text = generateSequence(this as Throwable) { it.cause }.joinToString(" ") { it.message.orEmpty() }.lowercase()
    return text.contains("expired") || text.contains("notafter") || text.contains("validity")
}

fun defaultHostnameVerifier(): javax.net.ssl.HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
