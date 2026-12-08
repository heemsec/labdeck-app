package dev.heems.labdeck.net.tls

import android.net.http.X509TrustManagerExtensions
import java.security.KeyStore
import java.security.cert.X509Certificate
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Platform trust, including Android's Certificate Transparency check.
 * Self-signed and private CAs fail here on purpose. They are accepted only
 * through a leaf pin or an imported CA, which do not consult this verifier.
 */
class AndroidSystemTrust : SystemTrust {
    private val extensions: X509TrustManagerExtensions by lazy {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        val manager = factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        X509TrustManagerExtensions(manager)
    }

    override fun verify(chain: List<X509Certificate>, host: String): Boolean {
        if (chain.isEmpty()) return false
        return try {
            val auth = if (chain.first().publicKey.algorithm.equals("EC", ignoreCase = true)) "ECDHE_ECDSA" else "ECDHE_RSA"
            extensions.checkServerTrusted(chain.toTypedArray(), auth, host)
            hostnameMatches(chain.first(), host)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }
}
