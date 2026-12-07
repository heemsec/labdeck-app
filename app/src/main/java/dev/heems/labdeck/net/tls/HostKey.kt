package dev.heems.labdeck.net.tls

import java.net.IDN
import java.net.URI

@JvmInline
value class HostKey private constructor(val value: String) {
    val host: String get() = value.substringBeforeLast(':').removeSurrounding("[", "]")
    val port: Int get() = value.substringAfterLast(':').toInt()

    override fun toString(): String = value

    companion object {
        private val schemes = setOf("http", "https", "ws", "wss")

        fun from(url: String): HostKey? {
            val trimmed = url.trim()
            val uri = try {
                URI(trimmed)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                return null
            }
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme !in schemes) return null
            val rawHost = uri.host?.trim()?.trim('.')?.removePrefix("[")?.removeSuffix("]") ?: return null
            if (rawHost.isEmpty()) return null
            val ascii = try {
                IDN.toASCII(rawHost).lowercase()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                return null
            }
            val port = if (uri.port != -1) uri.port else if (scheme == "http" || scheme == "ws") 80 else 443
            if (port !in 1..65535) return null
            return of(ascii, port)
        }

        fun of(host: String, port: Int): HostKey {
            val normalized = host.trim().trim('.').lowercase()
            val shown = if (':' in normalized) "[$normalized]" else normalized
            return HostKey("$shown:$port")
        }
    }
}
