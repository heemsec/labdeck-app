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
) {
    val reason: String get() = reasonCode.name
}

fun interface HostResolver {
    fun resolve(host: String): List<InetAddress>
}

class LanGate(
    private val policy: () -> LanPolicy = { LanPolicy() },
    private val resolver: HostResolver = HostResolver { host ->
        InetAddress.getAllByName(host).toList()
    },
) {
    fun decide(hostOrUrl: String): GateDecision {
        val isUrl = hostOrUrl.trim().contains("://")
        val current = policy()
        val first = GateEval.evaluate(
            GateRequest(hostOrUrl, isUrl, emptyList(), resolveError = true),
            current,
        )
        val result = if (first.resolveCalled && first.reasonCode == LanReasonCode.BLOCKED_RESOLVE_FAILED) {
            val host = first.canonicalHost ?: return toDecision(first)
            val resolved = try {
                resolver.resolve(host)
            } catch (_: Exception) {
                return toDecision(first)
            }
            GateEval.evaluate(
                GateRequest(
                    raw = hostOrUrl,
                    isUrl = isUrl,
                    resolvedIps = resolved.map { it.hostAddress ?: "" },
                    resolveError = resolved.isEmpty(),
                ),
                current,
            )
        } else {
            first
        }
        return toDecision(result)
    }

    fun evaluate(request: GateRequest): GateResult = GateEval.evaluate(request, policy())

    private fun toDecision(result: GateResult): GateDecision {
        val addresses = result.connectIps.mapNotNull { text ->
            literalAddress(text) ?: runCatching { InetAddress.getByName(text) }.getOrNull()
        }
        return GateDecision(result.allowed, result.canonicalHost ?: "", result.reasonCode, addresses)
    }
}

fun extractHost(hostOrUrl: String): String? {
    val result = GateEval.evaluate(GateRequest(hostOrUrl, hostOrUrl.trim().contains("://")), LanPolicy())
    return result.canonicalHost
}

fun editorHttpsUrl(raw: String): String = normalizeServiceUrl(raw).normalized ?: raw.trim()
