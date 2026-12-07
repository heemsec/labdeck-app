package dev.heems.labdeck.net.tls

import dev.heems.labdeck.security.pin.PinRepository
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext

class BoundHostInterceptor(private val key: HostKey) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        if (HostKey.of(url.host, url.port) != key) throw IOException("redirect left ${key.value}")
        return chain.proceed(chain.request())
    }
}

class PinnedClientFactory(
    private val base: OkHttpClient,
    private val pins: PinRepository,
    private val evaluator: TrustEvaluator,
    private val onRenewed: (TrustDecision.RenewedSameKey) -> Unit = {},
) {
    private val cache = ConcurrentHashMap<HostKey, Pair<Long, OkHttpClient>>()
    private val order = ArrayDeque<HostKey>()

    fun forUrl(url: String): OkHttpClient {
        val key = HostKey.from(url) ?: throw IOException("unsupported url")
        if (url.trim().startsWith("http://")) {
            return base.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .addNetworkInterceptor(BoundHostInterceptor(key))
                .build()
        }
        val version = pins.version.value
        cache[key]?.let { (cachedVersion, client) ->
            if (cachedVersion == version) return client
        }
        val manager = PinningTrustManager(key, { pins.peek(key) }, evaluator, onRenewed)
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(manager), null) }
        val client = base.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .sslSocketFactory(context.socketFactory, manager)
            .hostnameVerifier(verifier(key))
            .addNetworkInterceptor(BoundHostInterceptor(key))
            .build()
        synchronized(order) {
            cache[key] = version to client
            order.remove(key)
            order.addLast(key)
            while (cache.size > 32) {
                val oldest = order.removeFirstOrNull() ?: break
                if (oldest != key) cache.remove(oldest)
            }
        }
        return client
    }

    private fun verifier(key: HostKey) = HostnameVerifier { host, session ->
        when (pins.peek(key)?.mode) {
            PinMode.LEAF.name -> host.equals(key.host, ignoreCase = true)
            PinMode.LOCAL_CA.name, PinMode.SYSTEM.name -> {
                val cert = session.peerCertificates.firstOrNull() as? X509Certificate ?: return@HostnameVerifier false
                hostnameMatches(cert, host)
            }
            else -> false
        }
    }
}
