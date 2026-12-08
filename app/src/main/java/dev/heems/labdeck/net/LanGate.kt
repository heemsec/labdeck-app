package dev.heems.labdeck.net

import java.net.InetAddress

data class LanPolicy(
    val suffixes: Set<String> = DEFAULT_SUFFIXES,
    val vpnCidrs: List<Cidr> = emptyList(),
) {
    companion object {
        val DEFAULT_SUFFIXES = setOf("lab", "home.arpa", "internal")
    }
}

data class GateDecision(
    val allowed: Boolean,
    val host: String,
    val reasonCode: LanReasonCode,
    val addresses: List<InetAddress> = emptyList(),
    val connectIps: List<String> = emptyList(),
) {
    val reason: String get() = reasonCode.name
}

fun interface HostResolver {
    /** Address strings, kept as the resolver returned them so mapped forms stay intact. */
    fun resolve(host: String): List<String>
}

class LanGate(
    private val policy: () -> LanPolicy = { LanPolicy() },
    private val resolver: HostResolver = HostResolver { host ->
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
    },
) {
    fun decide(hostOrUrl: String, mode: EvalMode = EvalMode.DNS, asUrl: Boolean = looksLikeUrl(hostOrUrl)): GateDecision {
        val isUrl = asUrl
        val current = policy()
        val first = GateEval.evaluate(
            GateRequest(hostOrUrl, isUrl, emptyList(), resolveError = true, mode = mode),
            current,
        )
        val result = if (first.resolveCalled && first.reasonCode == LanReasonCode.BLOCKED_RESOLVE_FAILED) {
            val host = first.canonicalHost ?: return toDecision(first)
            val resolved = try {
                resolver.resolve(host)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                return toDecision(first)
            }
            GateEval.evaluate(
                GateRequest(
                    raw = hostOrUrl,
                    isUrl = isUrl,
                    resolvedIps = resolved,
                    resolveError = resolved.isEmpty(),
                    mode = mode,
                ),
                current,
            )
        } else {
            first
        }
        return toDecision(result)
    }

    /**
     * Classifies a host without calling the resolver. UI-thread WebView callbacks use this.
     * A name that would otherwise need DNS is treated as not-yet-resolved and allowed through
     * to [shouldInterceptRequest], which runs off the main thread and calls [decide].
     */
    fun checkSyntax(hostOrUrl: String, asUrl: Boolean = looksLikeUrl(hostOrUrl)): GateDecision {
        val first = GateEval.evaluate(
            GateRequest(hostOrUrl, asUrl, emptyList(), resolveError = false),
            policy(),
        )
        if (first.resolveCalled && first.reasonCode == LanReasonCode.BLOCKED_RESOLVE_FAILED) {
            return GateDecision(true, first.canonicalHost ?: "", LanReasonCode.ALLOWED_NAME_RESOLVED_PRIVATE)
        }
        return toDecision(first)
    }

    fun evaluate(request: GateRequest): GateResult = GateEval.evaluate(request, policy())

    private fun toDecision(result: GateResult): GateDecision {
        val addresses = result.connectIps.mapNotNull { text ->
            literalAddress(text) ?: runCatching { InetAddress.getByName(text) }.getOrNull()
        }
        return GateDecision(
            result.allowed,
            result.canonicalHost ?: "",
            result.reasonCode,
            addresses,
            result.connectIps,
        )
    }
}

internal fun looksLikeUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if ("://" in trimmed) return true
    val bare = trimmed.removePrefix("[").substringBefore(']').substringBefore('%')
    val ipv6 = bare.count { it == ':' } >= 2 &&
        bare.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
    if (ipv6) return false
    return Regex("^[A-Za-z][A-Za-z0-9+.-]*:(?![0-9])").containsMatchIn(trimmed)
}

fun extractHost(hostOrUrl: String): String? {
    val result = GateEval.evaluate(GateRequest(hostOrUrl, hostOrUrl.trim().contains("://")), LanPolicy())
    return result.canonicalHost
}

fun editorHttpsUrl(raw: String): String = normalizeServiceUrl(raw).normalized ?: raw.trim()
