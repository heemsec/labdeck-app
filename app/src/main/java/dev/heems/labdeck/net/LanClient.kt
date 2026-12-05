package dev.heems.labdeck.net

import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException

class LanDns(
    private val gate: LanGate,
    private val onBlocked: (String, Int, String, String) -> Unit = { _, _, _, _ -> },
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val decision = gate.decide(hostname)
        if (!decision.allowed) {
            onBlocked(decision.host.ifBlank { hostname }, 0, decision.reason, "okhttp")
            throw UnknownHostException("Blocked ${decision.host}: ${decision.reason}")
        }
        return decision.addresses
    }
}

class LanInterceptor(
    private val gate: LanGate,
    private val redirectsOnly: Boolean = false,
    private val onBlocked: (String, Int, String, String) -> Unit = { _, _, _, _ -> },
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (redirectsOnly && request.url.host == chain.call().request().url.host) {
            return chain.proceed(request)
        }
        val decision = gate.decide(request.url.host)
        if (!decision.allowed) {
            onBlocked(decision.host.ifBlank { request.url.host }, request.url.port, decision.reason, "okhttp")
            throw IOException("Blocked ${decision.host}: ${decision.reason}")
        }
        return chain.proceed(request)
    }
}

fun gatedClient(
    gate: LanGate,
    onBlocked: (String, Int, String, String) -> Unit,
): OkHttpClient {
    return OkHttpClient.Builder()
        .dns(LanDns(gate, onBlocked))
        .addInterceptor(LanInterceptor(gate, onBlocked = onBlocked))
        .addNetworkInterceptor(LanInterceptor(gate, redirectsOnly = true, onBlocked = onBlocked))
        .build()
}
