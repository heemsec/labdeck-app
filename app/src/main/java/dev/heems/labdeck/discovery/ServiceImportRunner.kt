package dev.heems.labdeck.discovery

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.failureText
import dev.heems.labdeck.integrations.kuma.UptimeKuma
import dev.heems.labdeck.integrations.npm.NginxProxyManager
import dev.heems.labdeck.integrations.npm.NpmProxyHost
import dev.heems.labdeck.integrations.proxmox.Proxmox
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.ui.icons.ServiceIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class ImportEnvironment(
    val demoMode: Boolean,
    val permissionOff: Boolean,
    val source: DiscoverySource,
    val baseUrl: String,
    val token: String = "",
    val identity: String = "",
    val secret: String = "",
    val slug: String = "",
)

/**
 * User-started import from a connected integration.
 * Credentials stay on the saved origin. Nothing is written here.
 */
class ServiceImportRunner(
    private val gate: LanGate,
    private val proxmox: Proxmox,
    private val npm: NginxProxyManager,
    private val kuma: UptimeKuma,
) {
    suspend fun run(
        saved: List<ServiceEntity>,
        environment: ImportEnvironment,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> },
    ): DiscoveryReport = withContext(Dispatchers.IO) {
        if (environment.demoMode) {
            onProgress(1, 1, "Sample import")
            return@withContext sampleImport(environment.source, saved)
        }
        if (environment.source == DiscoverySource.LAN) {
            return@withContext DiscoveryReport(false, false, false, environment.source, "Choose an integration to import from.", emptyList())
        }
        if (environment.permissionOff) {
            return@withContext DiscoveryReport(
                false, false, false, environment.source,
                "Local network permission is off. Import did not run.",
                emptyList(),
            )
        }
        val decision = gate.decide(environment.baseUrl, asUrl = true)
        if (!decision.allowed) {
            return@withContext DiscoveryReport(
                false, false, false, environment.source,
                "That address is not on the LAN.",
                emptyList(),
            )
        }
        try {
            when (environment.source) {
                DiscoverySource.PROXMOX -> importProxmox(saved, environment, onProgress)
                DiscoverySource.NPM -> importNpm(saved, environment, onProgress)
                DiscoverySource.UPTIME_KUMA -> importKuma(saved, environment, onProgress)
                DiscoverySource.LAN -> error("unreachable")
            }
        } catch (cancelled: CancellationException) {
            DiscoveryReport(
                sample = false,
                ranNetwork = true,
                cancelled = true,
                source = environment.source,
                headline = "Import stopped. Nothing was added.",
                candidates = emptyList(),
            )
        }
    }

    private suspend fun importProxmox(
        saved: List<ServiceEntity>,
        environment: ImportEnvironment,
        onProgress: (Int, Int, String) -> Unit,
    ): DiscoveryReport {
        onProgress(0, 1, "Reading Proxmox")
        val resources = proxmox.resources(environment.baseUrl, environment.token)
        if (resources is CallResult.Failed) {
            return failed(environment.source, failureText(resources.failure))
        }
        val guests = (resources as CallResult.Ok).value.second
        val found = mutableListOf<DiscoveryCandidate>()
        candidateFromUrl(
            name = "Proxmox",
            url = environment.baseUrl,
            source = DiscoverySource.PROXMOX,
            sample = false,
            detail = "The Proxmox address you connected.",
            iconKey = "proxmox",
            groupName = "Server",
        )?.let { found += it }
        guests.forEachIndexed { index, guest ->
            coroutineContext.ensureActive()
            onProgress(index + 1, guests.size.coerceAtLeast(1), guest.name)
            val addresses = proxmox.guestAddresses(environment.baseUrl, environment.token, guest)
            val ip = (addresses as? CallResult.Ok)?.value?.firstOrNull { gate.decide(it).allowed }
            if (ip == null) {
                found += missingAddressCandidate(
                    guest.name.ifBlank { "Guest ${guest.vmid}" },
                    DiscoverySource.PROXMOX,
                    sample = false,
                    detail = "Proxmox did not report a LAN address for this guest.",
                )
            } else {
                val name = guest.name.ifBlank { "Guest ${guest.vmid}" }
                found += candidateFromUrl(
                    name = name,
                    url = httpUrlForAddress(ip),
                    source = DiscoverySource.PROXMOX,
                    sample = false,
                    detail = "Address reported by Proxmox.",
                    iconKey = "linux",
                    groupName = "Server",
                ) ?: missingAddressCandidate(
                    name,
                    DiscoverySource.PROXMOX,
                    sample = false,
                    detail = "Proxmox reported an address that could not be turned into a service URL.",
                )
            }
        }
        return finished(environment.source, found, saved, "Review the Proxmox services. Nothing is added until you confirm.")
    }

    private suspend fun importNpm(
        saved: List<ServiceEntity>,
        environment: ImportEnvironment,
        onProgress: (Int, Int, String) -> Unit,
    ): DiscoveryReport {
        onProgress(0, 1, "Signing in to Nginx Proxy Manager")
        val session = npm.login(environment.baseUrl, environment.identity, environment.secret)
        if (session is CallResult.Failed) return failed(environment.source, failureText(session.failure))
        coroutineContext.ensureActive()
        onProgress(1, 2, "Reading proxy hosts")
        val hosts = npm.proxyHostDetails(environment.baseUrl, (session as CallResult.Ok).value.token)
        if (hosts is CallResult.Failed) return failed(environment.source, failureText(hosts.failure))
        val found = mutableListOf<DiscoveryCandidate>()
        candidateFromUrl(
            name = "Nginx Proxy Manager",
            url = environment.baseUrl,
            source = DiscoverySource.NPM,
            sample = false,
            detail = "The Nginx Proxy Manager address you connected.",
            iconKey = "nginx-proxy-manager",
            groupName = "Network",
        )?.let { found += it }
        (hosts as CallResult.Ok).value.filter { it.enabled }.forEach { host ->
            coroutineContext.ensureActive()
            found += npmCandidates(host)
        }
        return finished(environment.source, found, saved, "Review the proxy hosts. Nothing is added until you confirm.")
    }

    private fun npmCandidates(host: NpmProxyHost): List<DiscoveryCandidate> {
        val rows = mutableListOf<DiscoveryCandidate>()
        host.names.forEach { name ->
            val scheme = if (host.sslForced) "https" else "http"
            val url = "$scheme://${bracketHost(name)}/"
            if (gate.decide(url, asUrl = true).allowed) {
                val known = KnownServices.all.firstOrNull { name.contains(it.id.replace("-", ""), ignoreCase = true) || name.contains(it.name, ignoreCase = true) }
                rows += candidateFromUrl(
                    name = known?.name ?: name,
                    url = url,
                    source = DiscoverySource.NPM,
                    sample = false,
                    detail = "Name listed by Nginx Proxy Manager.",
                    iconKey = known?.iconKey ?: iconForName(name),
                    groupName = known?.groupName ?: "Network",
                ) ?: missingAddressCandidate(
                    name,
                    DiscoverySource.NPM,
                    sample = false,
                    detail = "Nginx Proxy Manager listed a name that could not be turned into a service URL.",
                )
            }
        }
        if (rows.isEmpty() && host.forwardHost.isNotBlank()) {
            val scheme = if (host.forwardScheme.equals("https", true)) "https" else "http"
            val port = host.forwardPort
            val defaultPort = if (scheme == "https") 443 else 80
            val shown = bracketHost(host.forwardHost)
            val authority = if (port == defaultPort) shown else "$shown:$port"
            val url = "$scheme://$authority/"
            if (gate.decide(url, asUrl = true).allowed) {
                val label = host.names.firstOrNull() ?: host.forwardHost
                rows += candidateFromUrl(
                    name = label,
                    url = url,
                    source = DiscoverySource.NPM,
                    sample = false,
                    detail = "Forward address listed by Nginx Proxy Manager.",
                    iconKey = iconForName(label),
                    groupName = "Server",
                ) ?: missingAddressCandidate(
                    label,
                    DiscoverySource.NPM,
                    sample = false,
                    detail = "Nginx Proxy Manager listed a forward address that could not be turned into a service URL.",
                )
            }
        }
        if (rows.isEmpty()) {
            rows += missingAddressCandidate(
                host.names.firstOrNull() ?: "Proxy host",
                DiscoverySource.NPM,
                sample = false,
                detail = "Nginx Proxy Manager did not list a LAN address for this host.",
            )
        }
        return rows
    }

    private suspend fun importKuma(
        saved: List<ServiceEntity>,
        environment: ImportEnvironment,
        onProgress: (Int, Int, String) -> Unit,
    ): DiscoveryReport {
        onProgress(0, 1, "Reading the Uptime Kuma status page")
        val monitors = kuma.monitors(environment.baseUrl, environment.slug)
        if (monitors is CallResult.Failed) return failed(environment.source, failureText(monitors.failure))
        val found = mutableListOf<DiscoveryCandidate>()
        candidateFromUrl(
            name = "Uptime Kuma",
            url = environment.baseUrl,
            source = DiscoverySource.UPTIME_KUMA,
            sample = false,
            detail = "The Uptime Kuma address you connected.",
            iconKey = "uptime-kuma",
            groupName = "Monitoring",
        )?.let { found += it }
        (monitors as CallResult.Ok).value.forEachIndexed { index, monitor ->
            coroutineContext.ensureActive()
            onProgress(index + 1, monitors.value.size.coerceAtLeast(1), monitor.name)
            val url = monitor.url
            if (url.isNullOrBlank() || !gate.decide(url, asUrl = "://" in url).allowed) {
                found += missingAddressCandidate(
                    monitor.name,
                    DiscoverySource.UPTIME_KUMA,
                    sample = false,
                    detail = if (url.isNullOrBlank()) {
                        "Uptime Kuma did not include an address for this monitor."
                    } else {
                        "The monitor address is not on the LAN."
                    },
                )
            } else {
                val known = KnownServices.all.firstOrNull { monitor.name.contains(it.name, ignoreCase = true) }
                found += candidateFromUrl(
                    name = monitor.name,
                    url = if ("://" in url) url else "https://$url",
                    source = DiscoverySource.UPTIME_KUMA,
                    sample = false,
                    detail = "Address listed on the status page.",
                    iconKey = known?.iconKey.orEmpty(),
                    groupName = known?.groupName ?: "Monitoring",
                ) ?: missingAddressCandidate(monitor.name, DiscoverySource.UPTIME_KUMA, false, "The monitor address could not be read.")
            }
        }
        return finished(environment.source, found, saved, "Review the Uptime Kuma monitors. Nothing is added until you confirm.")
    }

    private fun finished(
        source: DiscoverySource,
        found: List<DiscoveryCandidate>,
        saved: List<ServiceEntity>,
        headline: String,
    ): DiscoveryReport {
        val marked = markDuplicates(dedupeCandidates(found), saved)
        return DiscoveryReport(
            sample = false,
            ranNetwork = true,
            cancelled = false,
            source = source,
            headline = headline,
            candidates = marked,
            skipped = marked.filter { it.missingAddress }.map { "${it.name}: ${it.detail}" },
        )
    }

    private fun failed(source: DiscoverySource, message: String) = DiscoveryReport(
        sample = false,
        ranNetwork = true,
        cancelled = false,
        source = source,
        headline = message,
        candidates = emptyList(),
    )
}

private fun iconForName(name: String): String {
    val key = name.lowercase().replace(" ", "-")
    return ServiceIcons.find(key)?.key
        ?: KnownServices.all.firstOrNull { name.contains(it.name, ignoreCase = true) }?.iconKey.orEmpty()
}
