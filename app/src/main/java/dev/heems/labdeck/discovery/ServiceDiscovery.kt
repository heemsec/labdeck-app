package dev.heems.labdeck.discovery

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.tls.HostKey
import java.net.URI
import java.util.UUID

enum class DiscoverySource { LAN, PROXMOX, UPTIME_KUMA, NPM }

data class DiscoveryCandidate(
    val key: String,
    val name: String,
    val groupName: String,
    val url: String,
    val iconKey: String,
    val host: String,
    val port: Int,
    val source: DiscoverySource,
    val detail: String,
    val duplicate: Boolean = false,
    val missingAddress: Boolean = false,
    val sample: Boolean = false,
)

data class DiscoveryReport(
    val sample: Boolean,
    val ranNetwork: Boolean,
    val cancelled: Boolean,
    val source: DiscoverySource,
    val headline: String,
    val candidates: List<DiscoveryCandidate>,
    val skipped: List<String> = emptyList(),
)

fun endpointOf(url: String): Pair<String, Int>? {
    val key = HostKey.from(url) ?: return null
    return key.host.lowercase() to key.port
}

fun alreadySaved(url: String, saved: List<ServiceEntity>): Boolean {
    val endpoint = endpointOf(url) ?: return saved.any { it.url.trim().equals(url.trim(), ignoreCase = true) }
    return saved.any { service ->
        val other = endpointOf(service.url)
        other != null && other.first == endpoint.first && other.second == endpoint.second
    }
}

fun markDuplicates(candidates: List<DiscoveryCandidate>, saved: List<ServiceEntity>): List<DiscoveryCandidate> =
    candidates.map { candidate ->
        candidate.copy(duplicate = !candidate.missingAddress && alreadySaved(candidate.url, saved))
    }

fun dedupeCandidates(candidates: List<DiscoveryCandidate>): List<DiscoveryCandidate> {
    val seen = mutableSetOf<String>()
    return candidates.filter { candidate ->
        if (candidate.missingAddress) {
            true
        } else {
            val endpoint = endpointOf(candidate.url)
            val key = if (endpoint != null) "${endpoint.first}:${endpoint.second}" else candidate.url.trim().lowercase()
            seen.add(key)
        }
    }
}

fun bracketHost(host: String): String {
    val trimmed = host.trim().removeSurrounding("[", "]")
    return if (':' in trimmed) "[$trimmed]" else trimmed
}

fun isIpv4Literal(value: String): Boolean {
    val parts = value.trim().split('.')
    return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
}

fun isIpv6Literal(value: String): Boolean {
    val host = value.trim().removeSurrounding("[", "]").substringBefore('%')
    return ':' in host && host.any { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
}

fun serviceUrl(host: String, port: Int, https: Boolean): String {
    val scheme = if (https) "https" else "http"
    val defaultPort = if (https) 443 else 80
    val shown = bracketHost(host)
    val authority = if (port == defaultPort) shown else "$shown:$port"
    return "$scheme://$authority/"
}

fun httpUrlForAddress(address: String): String = "http://${bracketHost(address)}/"

data class ConfirmAddResult(
    val report: DiscoveryReport,
    val selected: Set<String>,
    val added: Int,
)

suspend fun confirmDiscoveryAdd(
    report: DiscoveryReport,
    selected: Set<String>,
    currentSaved: List<ServiceEntity>,
    save: suspend (DiscoveryCandidate) -> Boolean,
): ConfirmAddResult {
    val checked = markDuplicates(report.candidates, currentSaved)
    val chosen = checked.filter { it.key in selected && !it.duplicate && !it.missingAddress }
    val addedUrls = mutableListOf<String>()
    chosen.forEach { candidate ->
        if (save(candidate)) addedUrls += candidate.url
    }
    val savedAfter = currentSaved + addedUrls.mapIndexed { index, url ->
        ServiceEntity(
            id = "added-$index",
            name = "added",
            groupName = "Server",
            url = url,
            iconKey = "",
            checkType = "HTTP",
        )
    }
    val updated = report.copy(candidates = markDuplicates(checked, savedAfter))
    return ConfirmAddResult(updated, emptySet(), addedUrls.size)
}

fun candidateFromKnown(
    host: String,
    port: Int,
    known: KnownService?,
    source: DiscoverySource,
    sample: Boolean,
    detail: String,
): DiscoveryCandidate {
    val https = known?.httpsPorts?.contains(port) == true || port == 443 || port == 8006 || port == 8920
    val name = known?.name ?: if (https) "HTTPS service" else "HTTP service"
    return DiscoveryCandidate(
        key = "$source:$host:$port:${known?.id ?: "web"}",
        name = name,
        groupName = known?.groupName ?: "Server",
        url = serviceUrl(host, port, https),
        iconKey = known?.iconKey.orEmpty(),
        host = host,
        port = port,
        source = source,
        detail = detail,
        sample = sample,
    )
}

fun candidateFromUrl(
    name: String,
    url: String,
    source: DiscoverySource,
    sample: Boolean,
    detail: String,
    iconKey: String = "",
    groupName: String = "Server",
): DiscoveryCandidate? {
    val endpoint = endpointOf(url) ?: return null
    return DiscoveryCandidate(
        key = "$source:${endpoint.first}:${endpoint.second}:$name",
        name = name.ifBlank { endpoint.first },
        groupName = groupName,
        url = url,
        iconKey = iconKey,
        host = endpoint.first,
        port = endpoint.second,
        source = source,
        detail = detail,
        sample = sample,
    )
}

fun missingAddressCandidate(
    name: String,
    source: DiscoverySource,
    sample: Boolean,
    detail: String,
): DiscoveryCandidate = DiscoveryCandidate(
    key = "$source:missing:$name",
    name = name,
    groupName = "Server",
    url = "",
    iconKey = "",
    host = "",
    port = 0,
    source = source,
    detail = detail,
    missingAddress = true,
    sample = sample,
)

fun sampleLanDiscovery(saved: List<ServiceEntity> = emptyList()): DiscoveryReport {
    val rows = listOf(
        candidateFromKnown("192.168.1.10", 8006, KnownServices.all[0], DiscoverySource.LAN, true, "Sample: port 8006 answered."),
        candidateFromKnown("192.168.1.20", 8123, KnownServices.all[1], DiscoverySource.LAN, true, "Sample: port 8123 answered."),
        candidateFromKnown("192.168.1.2", 80, KnownServices.all[2], DiscoverySource.LAN, true, "Sample: the page title named AdGuard Home."),
        candidateFromKnown("192.168.1.3", 80, KnownServices.all[3], DiscoverySource.LAN, true, "Sample: the page title named Pi-hole."),
        candidateFromKnown("192.168.1.11", 3001, KnownServices.all[4], DiscoverySource.LAN, true, "Sample: port 3001 answered."),
        candidateFromKnown("192.168.1.4", 81, KnownServices.all[5], DiscoverySource.LAN, true, "Sample: port 81 answered."),
        candidateFromKnown("192.168.1.40", 8096, KnownServices.all[6], DiscoverySource.LAN, true, "Sample: port 8096 answered."),
        candidateFromKnown("192.168.1.41", 32400, KnownServices.all[7], DiscoverySource.LAN, true, "Sample: port 32400 answered."),
    )
    return DiscoveryReport(
        sample = true,
        ranNetwork = false,
        cancelled = false,
        source = DiscoverySource.LAN,
        headline = "Sample discovery. These results are labeled examples.",
        candidates = markDuplicates(dedupeCandidates(rows), saved),
    )
}

fun sampleImport(source: DiscoverySource, saved: List<ServiceEntity> = emptyList()): DiscoveryReport {
    val rows = when (source) {
        DiscoverySource.PROXMOX -> listOf(
            candidateFromUrl("Proxmox", "https://192.168.1.10:8006/", source, true, "Sample: the saved Proxmox address.", "proxmox", "Server")
                ?: missingAddressCandidate("Proxmox", source, true, "Sample: the Proxmox address could not be read."),
            candidateFromUrl("media", "http://192.168.1.40/", source, true, "Sample: Proxmox reported this guest address.", "linux", "Server")
                ?: missingAddressCandidate("media", source, true, "Sample: the guest address could not be read."),
            missingAddressCandidate("backup", source, true, "Sample: Proxmox did not report an address for this guest."),
        )
        DiscoverySource.UPTIME_KUMA -> listOf(
            candidateFromUrl("Home Assistant", "http://192.168.1.20:8123/", source, true, "Sample: the status page included this address.", "home-assistant", "Home")
                ?: missingAddressCandidate("Home Assistant", source, true, "Sample: the monitor address could not be read."),
            missingAddressCandidate("NAS", source, true, "Sample: Uptime Kuma did not include an address for this monitor."),
        )
        DiscoverySource.NPM -> listOf(
            candidateFromUrl("jellyfin.example.lab", "https://jellyfin.example.lab/", source, true, "Sample: Nginx Proxy Manager listed this name.", "jellyfin", "Home")
                ?: missingAddressCandidate("jellyfin.example.lab", source, true, "Sample: the proxy name could not be read."),
            candidateFromUrl("192.168.1.41", "http://192.168.1.41:32400/", source, true, "Sample: Nginx Proxy Manager listed this forward address.", "plex", "Home")
                ?: missingAddressCandidate("192.168.1.41", source, true, "Sample: the forward address could not be read."),
        )
        DiscoverySource.LAN -> sampleLanDiscovery(saved).candidates
    }
    return DiscoveryReport(
        sample = true,
        ranNetwork = false,
        cancelled = false,
        source = source,
        headline = "Sample import. These results are labeled examples.",
        candidates = markDuplicates(dedupeCandidates(rows), saved),
        skipped = rows.filter { it.missingAddress }.map { "${it.name}: no address was reported." },
    )
}

fun discoveredService(candidate: DiscoveryCandidate): ServiceEntity = ServiceEntity(
    id = UUID.randomUUID().toString(),
    name = candidate.name,
    groupName = candidate.groupName,
    url = candidate.url,
    iconKey = candidate.iconKey,
    checkType = "HTTP",
)

fun hostAllowedForImport(url: String, allowed: (String) -> Boolean): Boolean {
    val host = runCatching { URI(url).host }.getOrNull() ?: return false
    return allowed(host)
}
