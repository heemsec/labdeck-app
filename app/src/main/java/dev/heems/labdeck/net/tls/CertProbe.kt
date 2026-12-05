package dev.heems.labdeck.net.tls

import dev.heems.labdeck.net.LanGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.annotation.SuppressLint
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

sealed interface ProbeResult {
    data class Ok(val chain: List<X509Certificate>, val handshakeMs: Long) : ProbeResult
    data class Blocked(val reason: String) : ProbeResult
    data class Failed(val kind: String, val message: String) : ProbeResult
}

/**
 * Records the server chain and closes before any HTTP bytes are written.
 * The capturing trust manager accepts only so the handshake can finish.
 * Callers must not reuse the socket.
 */
class CertProbe(
    private val gate: LanGate,
    private val onBlocked: (String, Int, String, String) -> Unit,
) {
    suspend fun handshake(key: HostKey): ProbeResult = withContext(Dispatchers.IO) {
        val decision = gate.decide(key.host)
        if (!decision.allowed) {
            onBlocked(decision.host.ifBlank { key.host }, key.port, decision.reason, "probe")
            return@withContext ProbeResult.Blocked(decision.reason)
        }
        val address = decision.addresses.firstOrNull()
            ?: return@withContext ProbeResult.Failed("NOT_TLS", "no address")
        val chain = mutableListOf<X509Certificate>()
        @SuppressLint("CustomX509TrustManager")
        val trust = object : X509TrustManager {
            override fun checkServerTrusted(certs: Array<X509Certificate>, authType: String) {
                chain += certs.toList()
            }
            override fun checkClientTrusted(certs: Array<X509Certificate>, authType: String) {
                throw CertificateException("no client auth")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        try {
            val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
            Socket().use { tcp ->
                tcp.connect(InetSocketAddress(address, key.port), 3_000)
                tcp.soTimeout = 4_000
                val ssl = context.socketFactory.createSocket(tcp, key.host, key.port, true) as SSLSocket
                if (dev.heems.labdeck.net.literalAddress(key.host) == null) {
                    val parameters = ssl.sslParameters
                    parameters.serverNames = listOf(SNIHostName(key.host))
                    ssl.sslParameters = parameters
                }
                val started = System.nanoTime()
                ssl.startHandshake()
                ssl.close()
                val elapsed = (System.nanoTime() - started) / 1_000_000
                if (chain.isEmpty()) ProbeResult.Failed("NOT_TLS", "no certificate")
                else ProbeResult.Ok(chain, elapsed)
            }
        } catch (_: SocketTimeoutException) {
            ProbeResult.Failed("TIMEOUT", "timed out")
        } catch (error: Exception) {
            ProbeResult.Failed("TLS_ALERT", error.message ?: "handshake failed")
        }
    }
}
