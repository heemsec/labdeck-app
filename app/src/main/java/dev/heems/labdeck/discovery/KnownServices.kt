package dev.heems.labdeck.discovery

data class KnownService(
    val id: String,
    val name: String,
    val groupName: String,
    val iconKey: String,
    val ports: Set<Int>,
    val httpsPorts: Set<Int> = emptySet(),
    val titleHints: List<String> = emptyList(),
    val bodyHints: List<String> = emptyList(),
)

object KnownServices {
    val all: List<KnownService> = listOf(
        KnownService(
            id = "proxmox",
            name = "Proxmox",
            groupName = "Server",
            iconKey = "proxmox",
            ports = setOf(8006),
            httpsPorts = setOf(8006),
            titleHints = listOf("proxmox"),
            bodyHints = listOf("proxmox", "pve-manager"),
        ),
        KnownService(
            id = "home-assistant",
            name = "Home Assistant",
            groupName = "Home",
            iconKey = "home-assistant",
            ports = setOf(8123),
            titleHints = listOf("home assistant"),
            bodyHints = listOf("home assistant", "hass"),
        ),
        KnownService(
            id = "adguard-home",
            name = "AdGuard Home",
            groupName = "Network",
            iconKey = "adguard-home",
            ports = setOf(80, 3000),
            titleHints = listOf("adguard"),
            bodyHints = listOf("adguard"),
        ),
        KnownService(
            id = "pi-hole",
            name = "Pi-hole",
            groupName = "Network",
            iconKey = "pi-hole",
            ports = setOf(80),
            titleHints = listOf("pi-hole"),
            bodyHints = listOf("pi-hole", "pi.hole"),
        ),
        KnownService(
            id = "uptime-kuma",
            name = "Uptime Kuma",
            groupName = "Monitoring",
            iconKey = "uptime-kuma",
            ports = setOf(3001),
            titleHints = listOf("uptime kuma"),
            bodyHints = listOf("uptime kuma", "uptime-kuma"),
        ),
        KnownService(
            id = "nginx-proxy-manager",
            name = "Nginx Proxy Manager",
            groupName = "Network",
            iconKey = "nginx-proxy-manager",
            ports = setOf(81),
            titleHints = listOf("nginx proxy manager"),
            bodyHints = listOf("nginx proxy manager", "nginxproxymanager"),
        ),
        KnownService(
            id = "jellyfin",
            name = "Jellyfin",
            groupName = "Home",
            iconKey = "jellyfin",
            ports = setOf(8096, 8920),
            httpsPorts = setOf(8920),
            titleHints = listOf("jellyfin"),
            bodyHints = listOf("jellyfin"),
        ),
        KnownService(
            id = "plex",
            name = "Plex",
            groupName = "Home",
            iconKey = "plex",
            ports = setOf(32400),
            titleHints = listOf("plex"),
            bodyHints = listOf("plex"),
        ),
    )

    fun byPort(port: Int): List<KnownService> = all.filter { port in it.ports }

    fun match(port: Int, hint: HttpHint?): KnownService? {
        val text = listOfNotNull(hint?.title, hint?.server, hint?.bodySnippet).joinToString(" ").lowercase()
        if (text.isNotBlank()) {
            if ("grafana" in text && "adguard" !in text) return null
            all.firstOrNull { service ->
                service.titleHints.any { it in text } || service.bodyHints.any { it in text }
            }?.let { return it }
        }
        val byPort = byPort(port)
        if (port == 80 || port == 3000) {
            if (hint == null) return if (port == 3000) byPort.singleOrNull() else null
            return byPort.singleOrNull { service ->
                service.titleHints.any { it in text } || service.bodyHints.any { it in text }
            }
        }
        if (byPort.size == 1) return byPort.single()
        return byPort.singleOrNull()
    }
}

data class HttpHint(
    val code: Int,
    val title: String = "",
    val server: String = "",
    val bodySnippet: String = "",
)
