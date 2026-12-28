package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CheckType
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.isPlaceholderUrl
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ProbeResult
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.net.tls.TrustEvaluator
import dev.heems.labdeck.security.pin.PinRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Read-only checkup of saved services. Every lookup goes through LanGate.
 * Sample mode returns before any network call and does not write.
 */
class SecurityCheckupRunner(
    private val gate: LanGate,
    private val pinnedClient: (String) -> OkHttpClient,
    private val certProbe: CertProbe,
    private val pins: PinRepository,
    private val evaluator: TrustEvaluator,
    private val onBlocked: (String, Int, String, String) -> Unit = { _, _, _, _ -> },
    private val handshake: suspend (HostKey) -> ProbeResult = { certProbe.handshake(it) },
    private val fetchHeaders: (String, Long, Boolean) -> HeaderRead = { url, timeout, _ ->
        readSecurityHeaders(pinnedClient(url), url, timeout)
    },
) {
    suspend fun run(
        services: List<ServiceEntity>,
        cas: List<SavedCa>,
        environment: CheckupEnvironment,
        onProgress: suspend (Int, Int, String) -> Unit = { _, _, _ -> },
    ): CheckupReport = withContext(Dispatchers.IO) {
        if (environment.demoMode || services.any { it.id.startsWith("demo-") }) {
            return@withContext sampleCheckupReport(services)
        }
        val extra = importedCaFindings(cas, environment.nowMs)
        if (services.isEmpty()) {
            return@withContext CheckupReport(
                sample = false,
                ranNetwork = false,
                headline = checkupHeadline(emptyList(), sample = false),
                services = emptyList(),
                extraFindings = extra,
            )
        }
        var ranNetwork = false
        val results = services.mapIndexed { index, service ->
            onProgress(index, services.size, service.name)
            val result = checkOne(service, environment)
            if (result.liveChecksRan) ranNetwork = true
            result
        }
        onProgress(services.size, services.size, "")
        CheckupReport(
            sample = false,
            ranNetwork = ranNetwork,
            headline = checkupHeadline(results, sample = false),
            services = results,
            extraFindings = extra,
        )
    }

    private suspend fun checkOne(service: ServiceEntity, environment: CheckupEnvironment): CheckupServiceResult {
        if (environment.demoMode || service.id.startsWith("demo-") || isPlaceholderUrl(service.url)) {
            return unchecked(
                service,
                if (isPlaceholderUrl(service.url) || service.id.startsWith("demo-")) {
                    "This card still uses an example address, so live checks stay off."
                } else {
                    "Sample mode does not check saved services on the network."
                },
            )
        }
        val key = hostKeyOf(service)
        val pin = key?.let { pins.peek(it) }
        val saved = savedServiceFindings(service, pin, environment).toMutableList()
        if (service.needsAttention) {
            return finish(
                service,
                saved,
                "This service needs attention, so the live checkup was skipped.",
                liveNeeded = true,
                liveChecksRan = false,
            )
        }
        if (service.checkType == CheckType.HA_ENTITY.name) {
            return finish(
                service,
                saved,
                "Integration checks are not in this build, so the live checkup was skipped.",
                liveNeeded = false,
                liveChecksRan = false,
            )
        }
        if (environment.permissionOff) {
            return finish(
                service,
                saved,
                "This phone is not allowed to use the local network, so live checks cannot run.",
                liveNeeded = true,
                liveChecksRan = false,
            )
        }
        if (!environment.atHome) {
            return finish(
                service,
                saved,
                "This phone looks away from home, so live checks did not run.",
                liveNeeded = true,
                liveChecksRan = false,
            )
        }
        val url = checkupUrl(service)
        val decision = gate.decide(if ("://" in service.url) service.url else url, asUrl = true)
        if (!decision.allowed) {
            onBlocked(decision.host.ifBlank { key?.host ?: service.url }, key?.port ?: 0, decision.reason, "checkup")
            return finish(
                service,
                saved,
                "LanGate blocked this address, so the phone never contacted it.",
                liveNeeded = true,
                liveChecksRan = false,
            )
        }
        val https = isHttpsService(service)
        val findings = saved.toMutableList()
        var liveRan = false
        var unchecked: String? = null
        var trust: TrustDecision? = null
        if (https && key != null) {
            liveRan = true
            when (val probe = handshake(key)) {
                is ProbeResult.Ok -> {
                    val leaf = probe.chain.first()
                    findings.removeAll {
                        it.kind == CheckupFindingKind.CERT_EXPIRED || it.kind == CheckupFindingKind.CERT_EXPIRING
                    }
                    trust = evaluator.evaluate(key, pin, probe.chain)
                    findings += liveCertFindings(
                        service = service,
                        pin = pin,
                        notBefore = leaf.notBefore.time,
                        notAfter = leaf.notAfter.time,
                        decision = trust,
                        nowMs = environment.nowMs,
                    )
                }
                is ProbeResult.Blocked -> {
                    unchecked = "LanGate blocked the TLS check for this host."
                }
                is ProbeResult.Failed -> {
                    unchecked = "The TLS handshake did not finish, so the live certificate check could not run."
                }
            }
        }
        val headersAllowed = needsLiveHttp(service) && (!https || pin != null) && trustAllowsHttp(trust, pin, https)
        if (headersAllowed) {
            liveRan = true
            val timeout = service.timeoutMs.coerceIn(200, 15_000)
            val read = fetchHeaders(url, timeout, https)
            if (read.headers == null) {
                unchecked = unchecked ?: "The HTTP request did not finish, so security headers could not be checked."
            } else {
                findings += headerFindings(service, https, read.headers)
                if (!read.note.isNullOrBlank()) {
                    unchecked = unchecked ?: read.note
                }
            }
        } else if (https && pin == null) {
            unchecked = unchecked ?: "Security headers were not read because the certificate is not approved yet."
        } else if (https && trust != null && trust !is TrustDecision.Trusted && trust !is TrustDecision.RenewedSameKey) {
            unchecked = unchecked ?: "Security headers were not read because the live certificate is not trusted."
        }
        val distinct = findings.distinctBy { it.kind }
        val liveNeeded = needsLiveHttp(service) || https
        return finish(service, distinct, unchecked, liveNeeded = liveNeeded, liveChecksRan = liveRan)
    }

    private fun finish(
        service: ServiceEntity,
        findings: List<CheckupFinding>,
        uncheckedReason: String?,
        liveNeeded: Boolean,
        liveChecksRan: Boolean,
    ): CheckupServiceResult {
        val outcome = serviceOutcome(findings, uncheckedReason, liveNeeded, liveChecksRan)
        return CheckupServiceResult(
            serviceId = service.id,
            serviceName = service.name,
            outcome = outcome,
            summary = serviceSummary(outcome, findings, uncheckedReason),
            findings = findings,
            uncheckedReason = if (outcome == CheckupServiceOutcome.UNCHECKED || (liveNeeded && !liveChecksRan) || uncheckedReason != null) {
                uncheckedReason
            } else {
                null
            },
            liveChecksRan = liveChecksRan,
        )
    }

    private fun unchecked(service: ServiceEntity, reason: String) = CheckupServiceResult(
        serviceId = service.id,
        serviceName = service.name,
        outcome = CheckupServiceOutcome.UNCHECKED,
        summary = reason,
        findings = emptyList(),
        uncheckedReason = reason,
        liveChecksRan = false,
    )
}

private fun trustAllowsHttp(trust: TrustDecision?, pin: Any?, https: Boolean): Boolean {
    if (!https) return true
    if (pin == null) return false
    return trust is TrustDecision.Trusted || trust is TrustDecision.RenewedSameKey
}

internal fun readSecurityHeaders(client: OkHttpClient, url: String, timeoutMs: Long): HeaderRead {
    var current = url
    var lastNote: String? = null
    repeat(5) { hop ->
        val request = try {
            Request.Builder().url(current).get().build()
        } catch (_: Exception) {
            return HeaderRead(null, "The HTTP request did not finish, so security headers could not be checked.")
        }
        val response = try {
            client.newCall(request).apply {
                timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
            }.execute()
        } catch (_: Exception) {
            return HeaderRead(null, "The HTTP request did not finish, so security headers could not be checked.")
        }
        response.use { reply ->
            val pairs = reply.headers.map { it.first to it.second }
            reply.body.close()
            val headers = sanitizeSecurityHeaders(pairs)
            if (reply.code in 300..399) {
                val location = reply.header("Location")
                val next = sameOriginRedirect(current, location)
                if (next == null) {
                    return HeaderRead(
                        null,
                        "The service redirected away from this host, so security headers were not judged.",
                    )
                }
                current = next
                lastNote = "Headers were read after a same-origin redirect."
                if (hop == 4) {
                    return HeaderRead(null, "The service kept redirecting, so security headers were not judged.")
                }
            } else if (reply.code >= 400) {
                return HeaderRead(null, "Security headers were not judged because the service returned HTTP ${reply.code}.")
            } else {
                return HeaderRead(headers, lastNote)
            }
        }
    }
    return HeaderRead(null, "The HTTP request did not finish, so security headers could not be checked.")
}

internal fun sameOriginRedirect(current: String, location: String?): String? {
    if (location.isNullOrBlank()) return null
    val base = try {
        URI(current)
    } catch (_: Exception) {
        return null
    }
    val next = try {
        base.resolve(location.trim())
    } catch (_: Exception) {
        return null
    }
    val scheme = next.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (!scheme.equals(base.scheme, ignoreCase = true)) return null
    val host = next.host ?: return null
    if (!host.equals(base.host, ignoreCase = true)) return null
    val nextPort = if (next.port != -1) next.port else if (scheme == "https") 443 else 80
    val basePort = if (base.port != -1) base.port else if (base.scheme.equals("https", true)) 443 else 80
    if (nextPort != basePort) return null
    if (next.userInfo != null) return null
    return next.toString()
}
