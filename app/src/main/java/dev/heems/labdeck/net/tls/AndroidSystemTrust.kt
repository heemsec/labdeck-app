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
    override fun verify(chain: List<X509Certificate>, host: String): Boolean {
        return try {
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            factory.init(null as KeyStore?)
            val manager = factory.trustManagers.filterIsInstance<X509TrustManager>().first()
            X509TrustManagerExtensions(manager).checkServerTrusted(chain.toTypedArray(), "RSA", host)
            true
        } catch (_: Exception) {
            false
        }
    }
}
