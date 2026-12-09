package dev.heems.labdeck.net.tls

import dev.heems.labdeck.security.pin.PinRepository
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.LinkedHashMap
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
    private val cache = PinnedClientCache()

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
        cache.get(key, version)?.let { return it }
        val manager = PinningTrustManager(key, { pins.peek(key) }, evaluator, onRenewed)
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(manager), null) }
        val client = base.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .sslSocketFactory(context.socketFactory, manager)
            .hostnameVerifier(verifier(key))
            .addNetworkInterceptor(BoundHostInterceptor(key))
            .build()
        cache.put(key, version, client).forEach { evicted ->
            evicted.connectionPool.evictAll()
            evicted.dispatcher.cancelAll()
        }
        return client
    }

    fun clear() {
        cache.drain().forEach { client ->
            client.connectionPool.evictAll()
            client.dispatcher.cancelAll()
        }
    }

    private fun verifier(key: HostKey) = HostnameVerifier { host, session ->
        when (pins.peek(key)?.mode) {
            PinMode.LEAF.name -> host.equals(key.host, ignoreCase = true) && peerNameMatches(session, host)
            PinMode.LOCAL_CA.name, PinMode.SYSTEM.name -> {
                val cert = session.peerCertificates.firstOrNull() as? X509Certificate ?: return@HostnameVerifier false
                hostnameMatches(cert, host)
            }
            else -> false
        }
    }

    private fun peerNameMatches(session: javax.net.ssl.SSLSession, host: String): Boolean {
        val cert = session.peerCertificates.firstOrNull() as? X509Certificate ?: return false
        return hostnameMatches(cert, host)
    }
}

/** Access-order cache. A hit moves the host to the newest end. The least recently used client is returned for closing. */
internal class PinnedClientCache(private val maxSize: Int = 32) {
    private val map = LinkedHashMap<HostKey, Pair<Long, OkHttpClient>>(16, 0.75f, true)

    fun get(key: HostKey, version: Long): OkHttpClient? = synchronized(map) {
        val cached = map[key] ?: return null
        if (cached.first != version) return null
        cached.second
    }

    fun put(key: HostKey, version: Long, client: OkHttpClient): List<OkHttpClient> = synchronized(map) {
        val previous = map.put(key, version to client)
        val closing = mutableListOf<OkHttpClient>()
        if (previous != null && previous.second !== client) closing += previous.second
        if (map.size > maxSize) {
            val eldest = map.entries.first()
            map.remove(eldest.key)
            if (eldest.value.second !== client && eldest.value.second !in closing) closing += eldest.value.second
        }
        closing
    }

    fun drain(): List<OkHttpClient> = synchronized(map) {
        val clients = map.values.map { it.second }
        map.clear()
        clients
    }
}
