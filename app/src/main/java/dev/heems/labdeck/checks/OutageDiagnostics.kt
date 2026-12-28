package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CheckType
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.isPlaceholderUrl
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ProbeResult
import dev.heems.labdeck.net.tls.sha256Hex
import dev.heems.labdeck.security.pin.PinRepository
import dev.heems.labdeck.tools.ToolSockets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

data class DiagnosticEnvironment(
    val demoMode: Boolean,
    val atHome: Boolean,
    val permissionOff: Boolean,
)

/**
 * Read-only checks for one saved service. Every lookup goes through LanGate.
 * Sample mode returns before any network call.
 */
class OutageDiagnostics(
    private val gate: LanGate,
    private val http: OkHttpClient,
    private val pinnedClient: (String) -> OkHttpClient,
    private val certProbe: CertProbe,
    private val pins: PinRepository,
    private val onBlocked: (String, Int, String, String) -> Unit = { _, _, _, _ -> },
    private val sampleStatus: (String) -> String? = { null },
    private val icmp: (String, Int) -> Boolean? = { ip, timeout -> ToolSockets.icmpReachable(ip, timeout) },
    private val tcp: (String, Int, Int) -> String = { ip, port, timeout -> ToolSockets.tcpState(ip, port, timeout) },
) {
    suspend fun run(service: ServiceEntity, environment: DiagnosticEnvironment): DiagnosticReport = withContext(Dispatchers.IO) {
        val facts = collect(service, environment)
        val host = hostOfServiceUrl(service.url)
        val port = facts.answeredPort ?: portOf(service)
        val steps = diagnosticSteps(facts, host.ifBlank { service.url }, port)
        val (cause, next) = interpretDiagnostics(facts)
        DiagnosticReport(
            serviceId = service.id,
            serviceName = service.name,
            steps = steps,
            likelyCause = cause,
            nextSteps = next,
            ranNetwork = !environment.demoMode && !environment.permissionOff && environment.atHome &&
                !isPlaceholderUrl(service.url) && service.checkType != CheckType.HA_ENTITY.name,
        )
    }

    private suspend fun collect(service: ServiceEntity, environment: DiagnosticEnvironment): ProbeFacts {
        val timeout = service.timeoutMs.toInt().coerceIn(200, 15_000)
        val https = service.url.trim().startsWith("https://", ignoreCase = true)
        if (environment.demoMode || service.id.startsWith("demo-")) {
            return ProbeFacts(
                sample = true,
                checkType = service.checkType,
                https = https,
                slowThresholdMs = service.slowThresholdMs,
                sampleStatus = sampleStatus(service.id),
            )
        }
        if (environment.permissionOff) {
            return ProbeFacts(permissionOff = true, checkType = service.checkType, https = https, slowThresholdMs = service.slowThresholdMs)
        }
        if (!environment.atHome) {
            return ProbeFacts(away = true, checkType = service.checkType, https = https, slowThresholdMs = service.slowThresholdMs)
        }
        if (isPlaceholderUrl(service.url)) {
            return ProbeFacts(placeholder = true, checkType = service.checkType, https = https, slowThresholdMs = service.slowThresholdMs)
        }
        if (service.checkType == CheckType.HA_ENTITY.name) {
            return ProbeFacts(unsupported = true, checkType = service.checkType, https = https, slowThresholdMs = service.slowThresholdMs)
        }
        val host = hostOfServiceUrl(service.url)
        val decision = gate.decide(if ("://" in service.url) service.url else host, asUrl = "://" in service.url)
        if (!decision.allowed) {
            onBlocked(decision.host.ifBlank { host }, portOf(service), decision.reason, "diagnose")
            return ProbeFacts(
                dnsOk = false,
                blockedReason = decision.reason,
                checkType = service.checkType,
                https = https,
                slowThresholdMs = service.slowThresholdMs,
            )
        }
        val address = decision.connectIps.firstOrNull() ?: decision.addresses.firstOrNull()?.hostAddress
        if (address.isNullOrBlank()) {
            return ProbeFacts(dnsOk = false, checkType = service.checkType, https = https, slowThresholdMs = service.slowThresholdMs)
        }
        val icmp = icmp(address, timeout.coerceAtMost(1_500))
        val port = portOf(service)
        var answeredPort = port
        val tcpState = if (service.checkType == CheckType.REACH.name && !hasExplicitPort(service.url)) {
            val first = tcp(address, 80, timeout)
            if (first == "OPEN") {
                answeredPort = 80
                first
            } else {
                answeredPort = 443
                tcp(address, 443, timeout)
            }
        } else {
            tcp(address, port, timeout)
        }
        var httpCode: Int? = null
        var httpError: String? = null
        var httpLatency: Long? = null
        if (service.checkType == CheckType.HTTP.name && tcpState == "OPEN") {
            val url = if ("://" in service.url) service.url.trim() else "https://${service.url.trim()}"
            val sample = healthHttpSample(url, service.timeoutMs, http, pinnedClient, certProbe) { pins.peek(it) != null }
            httpCode = sample.code
            httpError = sample.error
            httpLatency = sample.latencyMs
            if (sample.error == "Approve certificate") {
                httpCode = null
                httpError = "The certificate is not approved yet."
            }
        }
        var tlsAttempted = false
        var tlsOk: Boolean? = null
        var certExpired = false
        var certChanged = false
        if (https && tcpState == "OPEN") {
            val key = HostKey.from(if ("://" in service.url) service.url.trim() else "https://${service.url.trim()}")
            if (key != null) {
                tlsAttempted = true
                when (val handshake = certProbe.handshake(key)) {
                    is ProbeResult.Ok -> {
                        tlsOk = true
                        val leaf = handshake.chain.first()
                        certExpired = leaf.notAfter.time < System.currentTimeMillis() && pins.peek(key)?.allowExpired != true
                        val pin = pins.peek(key)
                        if (pin != null) {
                            val observed = sha256Hex(leaf.encoded)
                            val leafMatch = pin.certSha256 != null && pin.certSha256.equals(observed, ignoreCase = true)
                            val keyMatch = pin.spkiSha256 != null && pin.spkiSha256.equals(
                                sha256Hex(leaf.publicKey.encoded),
                                ignoreCase = true,
                            )
                            certChanged = !leafMatch && !keyMatch
                        }
                    }
                    is ProbeResult.Blocked -> {
                        tlsOk = false
                    }
                    is ProbeResult.Failed -> {
                        tlsOk = false
                    }
                }
            }
        }
        return ProbeFacts(
            dnsOk = true,
            icmp = icmp,
            tcp = tcpState,
            httpCode = httpCode,
            httpError = httpError,
            httpLatencyMs = httpLatency,
            slowThresholdMs = service.slowThresholdMs,
            tlsAttempted = tlsAttempted,
            tlsOk = tlsOk,
            certExpired = certExpired,
            certChanged = certChanged,
            https = https,
            checkType = service.checkType,
            answeredPort = answeredPort,
        )
    }

    private fun portOf(service: ServiceEntity): Int {
        val url = service.url.trim()
        val withScheme = if ("://" in url) url else if (service.checkType == CheckType.HTTP.name) "https://$url" else "http://$url"
        HostKey.from(withScheme)?.port?.let { return it }
        return if (url.startsWith("https://", true)) 443 else 80
    }

    private fun hasExplicitPort(url: String): Boolean {
        val trimmed = url.trim()
        val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
        return try {
            java.net.URI(withScheme).port != -1
        } catch (_: Exception) {
            false
        }
    }
}
