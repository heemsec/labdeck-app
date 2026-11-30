package dev.heems.labdeck.checks

import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit

data class HttpSample(
    val code: Int?,
    val latencyMs: Long,
    val certNotAfter: Long?,
    val error: String?,
) {
    val success: Boolean get() = code != null && code < 500
}

object HttpChecks {
    fun execute(client: OkHttpClient, url: String, timeoutMs: Long): HttpSample {
        val started = System.nanoTime()
        val request = try {
            Request.Builder().url(url).get().build()
        } catch (error: Exception) {
            return HttpSample(null, 0, null, error.message ?: "bad url")
        }
        return try {
            client.newCall(request).apply {
                timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
            }.execute().use { response ->
                val cert = response.handshake
                    ?.peerCertificates
                    ?.firstOrNull() as? X509Certificate
                response.body.close()
                HttpSample(
                    code = response.code,
                    latencyMs = elapsedMs(started),
                    certNotAfter = cert?.notAfter?.time,
                    error = if (response.code >= 500) "HTTP ${response.code}" else null,
                )
            }
        } catch (error: Exception) {
            HttpSample(null, elapsedMs(started), null, error.message ?: "request failed")
        }
    }

    private fun elapsedMs(started: Long): Long =
        ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0)
}
