package dev.heems.labdeck.ui.icons

import androidx.annotation.DrawableRes
import dev.heems.labdeck.R

internal data class ServiceIcon(
    val key: String,
    val label: String,
    @DrawableRes val light: Int,
    @DrawableRes val dark: Int,
)

internal object ServiceIcons {
    val all: List<ServiceIcon> = listOf(
        ServiceIcon("proxmox", "Proxmox VE", R.drawable.svc_proxmox, R.drawable.svc_proxmox),
        ServiceIcon("home-assistant", "Home Assistant", R.drawable.svc_home_assistant, R.drawable.svc_home_assistant),
        ServiceIcon("adguard-home", "AdGuard Home", R.drawable.svc_adguard_home, R.drawable.svc_adguard_home),
        ServiceIcon("pi-hole", "Pi-hole", R.drawable.svc_pi_hole, R.drawable.svc_pi_hole),
        ServiceIcon("uptime-kuma", "Uptime Kuma", R.drawable.svc_uptime_kuma, R.drawable.svc_uptime_kuma),
        ServiceIcon("nginx-proxy-manager", "Nginx Proxy Manager", R.drawable.svc_nginx_proxy_manager, R.drawable.svc_nginx_proxy_manager),
        ServiceIcon("jellyfin", "Jellyfin", R.drawable.svc_jellyfin, R.drawable.svc_jellyfin),
        ServiceIcon("plex", "Plex", R.drawable.svc_plex, R.drawable.svc_plex),
        ServiceIcon("sonarr", "Sonarr", R.drawable.svc_sonarr, R.drawable.svc_sonarr),
        ServiceIcon("radarr", "Radarr", R.drawable.svc_radarr, R.drawable.svc_radarr),
        ServiceIcon("prowlarr", "Prowlarr", R.drawable.svc_prowlarr, R.drawable.svc_prowlarr),
        ServiceIcon("bazarr", "Bazarr", R.drawable.svc_bazarr, R.drawable.svc_bazarr),
        ServiceIcon("lidarr", "Lidarr", R.drawable.svc_lidarr, R.drawable.svc_lidarr),
        ServiceIcon("jellyseerr", "Jellyseerr", R.drawable.svc_jellyseerr, R.drawable.svc_jellyseerr),
        ServiceIcon("qbittorrent", "qBittorrent", R.drawable.svc_qbittorrent, R.drawable.svc_qbittorrent),
        ServiceIcon("truenas", "TrueNAS (SCALE mark)", R.drawable.svc_truenas, R.drawable.svc_truenas),
        ServiceIcon("unraid", "Unraid", R.drawable.svc_unraid, R.drawable.svc_unraid),
        ServiceIcon("openmediavault", "openmediavault", R.drawable.svc_openmediavault, R.drawable.svc_openmediavault),
        ServiceIcon("synology", "Synology", R.drawable.svc_synology, R.drawable.svc_synology),
        ServiceIcon("portainer", "Portainer", R.drawable.svc_portainer, R.drawable.svc_portainer_dark),
        ServiceIcon("docker", "Docker", R.drawable.svc_docker, R.drawable.svc_docker_dark),
        ServiceIcon("grafana", "Grafana", R.drawable.svc_grafana, R.drawable.svc_grafana),
        ServiceIcon("prometheus", "Prometheus", R.drawable.svc_prometheus, R.drawable.svc_prometheus),
        ServiceIcon("nextcloud", "Nextcloud", R.drawable.svc_nextcloud, R.drawable.svc_nextcloud),
        ServiceIcon("immich", "Immich", R.drawable.svc_immich, R.drawable.svc_immich),
        ServiceIcon("vaultwarden", "Vaultwarden", R.drawable.svc_vaultwarden, R.drawable.svc_vaultwarden),
        ServiceIcon("gitea", "Gitea", R.drawable.svc_gitea, R.drawable.svc_gitea),
        ServiceIcon("forgejo", "Forgejo", R.drawable.svc_forgejo, R.drawable.svc_forgejo),
        ServiceIcon("traefik", "Traefik", R.drawable.svc_traefik, R.drawable.svc_traefik),
        ServiceIcon("caddy", "Caddy", R.drawable.svc_caddy, R.drawable.svc_caddy),
        ServiceIcon("authentik", "authentik", R.drawable.svc_authentik, R.drawable.svc_authentik),
        ServiceIcon("tailscale", "Tailscale", R.drawable.svc_tailscale, R.drawable.svc_tailscale_dark),
        ServiceIcon("wireguard", "WireGuard", R.drawable.svc_wireguard, R.drawable.svc_wireguard),
        ServiceIcon("unifi", "UniFi", R.drawable.svc_unifi, R.drawable.svc_unifi),
        ServiceIcon("pfsense", "pfSense", R.drawable.svc_pfsense, R.drawable.svc_pfsense),
        ServiceIcon("opnsense", "OPNsense", R.drawable.svc_opnsense, R.drawable.svc_opnsense),
        ServiceIcon("frigate", "Frigate", R.drawable.svc_frigate, R.drawable.svc_frigate_dark),
        ServiceIcon("node-red", "Node-RED", R.drawable.svc_node_red, R.drawable.svc_node_red),
        ServiceIcon("zigbee2mqtt", "Zigbee2MQTT", R.drawable.svc_zigbee2mqtt, R.drawable.svc_zigbee2mqtt),
        ServiceIcon("mosquitto", "Eclipse Mosquitto", R.drawable.svc_mosquitto, R.drawable.svc_mosquitto),
        ServiceIcon("esphome", "ESPHome", R.drawable.svc_esphome, R.drawable.svc_esphome),
        ServiceIcon("paperless-ngx", "Paperless-ngx", R.drawable.svc_paperless_ngx, R.drawable.svc_paperless_ngx_dark),
        ServiceIcon("syncthing", "Syncthing", R.drawable.svc_syncthing, R.drawable.svc_syncthing),
        ServiceIcon("homarr", "Homarr", R.drawable.svc_homarr, R.drawable.svc_homarr),
        ServiceIcon("sunshine", "Sunshine (game-stream host)", R.drawable.svc_sunshine, R.drawable.svc_sunshine),
        ServiceIcon("linux", "Linux (Tux)", R.drawable.svc_linux, R.drawable.svc_linux),
        ServiceIcon("ubuntu", "Ubuntu", R.drawable.svc_ubuntu, R.drawable.svc_ubuntu),
        ServiceIcon("debian", "Debian", R.drawable.svc_debian, R.drawable.svc_debian_dark),
    )

    fun find(key: String): ServiceIcon? = all.firstOrNull { it.key == key }
}
