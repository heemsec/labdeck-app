package dev.heems.labdeck.checks

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.isPlaceholderUrl
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ProbeResult
import dev.heems.labdeck.net.tls.sha256Hex
import dev.heems.labdeck.security.pin.PinRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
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
    private val onBlocked: (String, Int, String, String) -> Unit = { _, _, _, _ -> },
    private val handshake: suspend (HostKey) -> ProbeResult = { certProbe.handshake(it) },
    private val fetchHeaders: (String, Long, Boolean) -> SafeSecurityHeaders? = { url, timeout, https ->
        readSecurityHeaders(if (https) pinnedClient(url) else pinnedClient(url), url, timeout)
    },
) {
    suspend fun run(
        services: List<ServiceEntity>,
        cas: List<SavedCa>,
        environment: CheckupEnvironment,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> },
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
        if (https && key != null) {
            liveRan = true
            when (val probe = handshake(key)) {
                is ProbeResult.Ok -> {
                    val leaf = probe.chain.first()
                    findings.removeAll {
                        it.kind == CheckupFindingKind.CERT_EXPIRED || it.kind == CheckupFindingKind.CERT_EXPIRING
                    }
                    findings += liveCertFindings(
                        service = service,
                        pin = pin,
                        notBefore = leaf.notBefore.time,
                        notAfter = leaf.notAfter.time,
                        observedSha256 = sha256Hex(leaf.encoded),
                        observedSpki = sha256Hex(leaf.publicKey.encoded),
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
        val canFetchHeaders = needsLiveHttp(service) && (!https || pin != null)
        if (canFetchHeaders) {
            liveRan = true
            val timeout = service.timeoutMs.coerceIn(200, 15_000)
            val headers = fetchHeaders(url, timeout, https)
            if (headers == null) {
                unchecked = unchecked ?: "The HTTP request did not finish, so security headers could not be checked."
            } else {
                findings += headerFindings(service, https, headers)
            }
        } else if (https && pin == null) {
            unchecked = unchecked ?: "Security headers were not read because the certificate is not approved yet."
        }
        val distinct = findings.distinctBy { it.kind }
        return finish(service, distinct, unchecked, liveNeeded = needsLiveHttp(service) || https, liveChecksRan = liveRan)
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

internal fun readSecurityHeaders(client: OkHttpClient, url: String, timeoutMs: Long): SafeSecurityHeaders? {
    val request = try {
        Request.Builder().url(url).get().build()
    } catch (_: Exception) {
        return null
    }
    return try {
        client.newCall(request).apply {
            timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
        }.execute().use { response ->
            val pairs = response.headers.map { it.first to it.second }
            response.body.close()
            sanitizeSecurityHeaders(pairs)
        }
    } catch (_: Exception) {
        null
    }
}
