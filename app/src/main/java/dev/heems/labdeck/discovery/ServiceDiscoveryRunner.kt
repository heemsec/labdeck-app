package dev.heems.labdeck.discovery

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.readCapped
import dev.heems.labdeck.tools.ToolGate
import dev.heems.labdeck.tools.ToolSockets
import dev.heems.labdeck.tools.ToolTarget
import dev.heems.labdeck.tools.ToolsDefaults
import dev.heems.labdeck.tools.scanHosts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class DiscoveryEnvironment(
    val demoMode: Boolean,
    val permissionOff: Boolean,
    val scanFrom: String,
)

/**
 * User-started LAN discovery. Every address goes through LanGate.
 * HTTPS pages are not fetched unless a certificate is already pinned, and pins are never written.
 */
class ServiceDiscoveryRunner(
    private val gate: LanGate,
    private val http: OkHttpClient,
    private val ports: ToolsDefaults = ToolsDefaults.FALLBACK,
    private val tcpOpen: (String, Int, Int) -> Boolean = { ip, port, timeout ->
        ToolSockets.tcpState(ip, port, timeout) == "OPEN"
    },
    private val fetchHttp: (String) -> HttpHint? = { url -> readHttpHint(http, url) },
    private val onBlocked: (String, Int, String, String) -> Unit = { _, _, _, _ -> },
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun run(
        saved: List<ServiceEntity>,
        environment: DiscoveryEnvironment,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> },
    ): DiscoveryReport = withContext(Dispatchers.IO) {
        if (environment.demoMode) {
            onProgress(1, 1, "Sample discovery")
            return@withContext sampleLanDiscovery(saved)
        }
        if (environment.permissionOff) {
            return@withContext DiscoveryReport(
                sample = false,
                ranNetwork = false,
                cancelled = false,
                source = DiscoverySource.LAN,
                headline = "Local network permission is off. Discovery did not run.",
                candidates = emptyList(),
            )
        }
        val vetted = ToolGate(gate).vet(environment.scanFrom)
        if (vetted is ToolTarget.Blocked) {
            onBlocked(environment.scanFrom, 0, vetted.reasonCode, "DISCOVERY")
            return@withContext DiscoveryReport(
                sample = false,
                ranNetwork = false,
                cancelled = false,
                source = DiscoverySource.LAN,
                headline = "That address is not on the LAN.",
                candidates = emptyList(),
            )
        }
        val start = (vetted as ToolTarget.Ok).connectIps.firstOrNull()
            ?: return@withContext DiscoveryReport(false, false, false, DiscoverySource.LAN, "No address to scan from.", emptyList())
        if (isIpv6Literal(environment.scanFrom) || isIpv6Literal(start) || !isIpv4Literal(start)) {
            return@withContext DiscoveryReport(
                sample = false,
                ranNetwork = false,
                cancelled = false,
                source = DiscoverySource.LAN,
                headline = "LAN scanning uses a /24 and needs an IPv4 address.",
                candidates = emptyList(),
            )
        }
        val hosts = scanHosts(start, 24)
        val probePorts = ports.scanPorts()
        val deadline = nowMs() + 90_000
        val limit = Semaphore(32)
        val found = mutableListOf<DiscoveryCandidate>()
        var cancelled = false
        try {
            coroutineScope {
                hosts.forEachIndexed { index, host ->
                    coroutineContext.ensureActive()
                    if (nowMs() > deadline) return@forEachIndexed
                    onProgress(index + 1, hosts.size, host)
                    val open = probePorts.map { port ->
                        async {
                            limit.withPermit {
                                coroutineContext.ensureActive()
                                if (nowMs() > deadline) return@withPermit null
                                val allowed = gate.decide(host)
                                if (!allowed.allowed) {
                                    onBlocked(host, port, allowed.reason, "DISCOVERY")
                                    return@withPermit null
                                }
                                val ip = allowed.connectIps.firstOrNull() ?: return@withPermit null
                                if (tcpOpen(ip, port, 400)) port else null
                            }
                        }
                    }.awaitAll().filterNotNull()
                    open.filter { it != 22 }.forEach { port ->
                        coroutineContext.ensureActive()
                        found += identify(host, port)
                    }
                }
            }
        } catch (cancelledError: CancellationException) {
            cancelled = true
        }
        val timedOut = nowMs() > deadline
        val marked = markDuplicates(dedupeCandidates(found), saved)
        DiscoveryReport(
            sample = false,
            ranNetwork = true,
            cancelled = cancelled,
            source = DiscoverySource.LAN,
            headline = when {
                cancelled -> "Discovery stopped. Nothing was added."
                timedOut && marked.isEmpty() -> "Stopped after 90 seconds. No services were recognized."
                timedOut -> "Stopped after 90 seconds. Review what was found. Nothing has been added."
                marked.isEmpty() -> "No services answered on this network."
                else -> "Review the services found on this network. Nothing is added until you confirm."
            },
            candidates = marked,
        )
    }

    private fun identify(host: String, port: Int): DiscoveryCandidate {
        val https = port == 443 || port == 8006 || port == 8920
        val hint = if (!https) {
            val url = serviceUrl(host, port, https = false)
            val decision = gate.decide(url, asUrl = true)
            if (!decision.allowed) {
                onBlocked(host, port, decision.reason, "DISCOVERY")
                null
            } else {
                fetchHttp(url)
            }
        } else {
            null
        }
        val known = KnownServices.match(port, hint)
        val detail = when {
            known != null && hint != null -> "Recognized from the page on port $port."
            known != null -> "Port $port answered."
            https -> "HTTPS answered on port $port. The certificate was not trusted or saved."
            else -> "HTTP answered on port $port."
        }
        return candidateFromKnown(host, port, known, DiscoverySource.LAN, sample = false, detail = detail)
    }
}

internal fun readHttpHint(http: OkHttpClient, url: String): HttpHint? = runCatching {
    val client = http.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(1_500, TimeUnit.MILLISECONDS)
        .build()
    client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
        val bytes = response.body.let { body ->
            readCapped(body.contentLength(), body.byteStream(), 32 * 1024)
        } ?: ByteArray(0)
        val text = bytes.toString(Charsets.UTF_8)
        HttpHint(
            code = response.code,
            title = TITLE.find(text)?.groupValues?.getOrNull(1).orEmpty(),
            server = response.header("Server").orEmpty(),
            bodySnippet = text.take(2_000),
        )
    }
}.getOrNull()

private val TITLE = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
