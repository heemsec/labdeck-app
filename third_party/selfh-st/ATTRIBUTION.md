# Service icon attribution

All 49 service marks in `services/` come from **selfh.st/icons** (https://selfh.st/icons, repo https://github.com/selfhst/icons), pinned to commit `b7abf9bc98f22bd2b29993b6260a4e73fcd32a58` (2026-11-26), and are licensed under the **Creative Commons Attribution 4.0 International license (CC BY 4.0)**. The full license text is in `LICENSE-selfhst-CC-BY-4.0.txt`; the license was checked in the repo's own `LICENSE` file, and GitHub detects it as `CC-BY-4.0`.

No icon came from homarr-labs/dashboard-icons. Its license was also checked at commit `8c880e6` (2026-11-30): the files are Apache-2.0, and the README disclaims trademark rights. If icons from that pack are added later, ship its `LICENSE` and keep any NOTICE.

## What CC BY 4.0 requires (section 3(a)) when we redistribute these files in the APK or repo
1. Credit the creator: "selfh.st/icons".
2. Include a URI or hyperlink to the license, or the license text itself.
3. Link to the source, if reasonably practicable.
4. State whether the files were modified. Files here are **unmodified**. If you recolor, crop, or convert to VectorDrawable, say "modified" (for example "converted to Android VectorDrawable").
5. Do not suggest that the licensor endorses LabDeck.

These conditions can be met in the About screen, NOTICE, and README (DESIGN.md §7.2, item 7).

**Suggested NOTICE / About text:**
> Service logos are from selfh.st/icons (https://github.com/selfhst/icons), licensed CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/). Logos have been converted to Android vector drawables. All product names, logos, and trademarks are the property of their respective owners, are used only to identify the corresponding services, and do not imply endorsement.

## Trademark caveat (applies to every icon)
CC BY 4.0 covers only selfh.st's copyright in these files. It grants **no trademark rights** (CC BY 4.0, section 2(b)(2)). Every mark belongs to its owner. Use is nominative: a mark only identifies the service a user configured. Do not use any mark in LabDeck's own branding, store listing art, or screenshots implying partnership. Keep the trademark-takedown path from DESIGN.md §7.2, item 8, and fall back to the monogram for any mark that is removed.

Variants: `<key>.svg` is the full-color mark. `<key>-light.svg` and `<key>-dark.svg` are selfh.st's monochrome white and black versions. `icon-map.json` → `dark_theme` gives the variant to use on dark surfaces. It uses the light version for docker, portainer, frigate, tailscale, paperless-ngx, and debian, whose default marks disappear on `#201F27`.

## Per-icon list
| Key | Product | Files | Source URL (default variant) | Notes |
|---|---|---|---|---|
| `proxmox` | Proxmox VE | `proxmox.svg`, `proxmox-light.svg`, `proxmox-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/proxmox.svg | Proxmox is a registered trademark of Proxmox Server Solutions GmbH. |
| `home-assistant` | Home Assistant | `home-assistant.svg`, `home-assistant-light.svg`, `home-assistant-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/home-assistant.svg | Home Assistant marks are held by the Open Home Foundation. |
| `adguard-home` | AdGuard Home | `adguard-home.svg`, `adguard-home-light.svg`, `adguard-home-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/adguard-home.svg | Owner trademark; nominative use only. |
| `pi-hole` | Pi-hole | `pi-hole.svg`, `pi-hole-light.svg`, `pi-hole-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/pi-hole.svg | Owner trademark; nominative use only. |
| `uptime-kuma` | Uptime Kuma | `uptime-kuma.svg`, `uptime-kuma-light.svg`, `uptime-kuma-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/uptime-kuma.svg | Owner trademark; nominative use only. |
| `nginx-proxy-manager` | Nginx Proxy Manager | `nginx-proxy-manager.svg`, `nginx-proxy-manager-light.svg`, `nginx-proxy-manager-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/nginx-proxy-manager.svg | Owner trademark; nominative use only. |
| `jellyfin` | Jellyfin | `jellyfin.svg`, `jellyfin-light.svg`, `jellyfin-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/jellyfin.svg | Owner trademark; nominative use only. |
| `plex` | Plex | `plex.svg`, `plex-light.svg`, `plex-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/plex.svg | MEDIUM: Plex brand guidelines govern logo use; nominative identification only. |
| `sonarr` | Sonarr | `sonarr.svg`, `sonarr-light.svg`, `sonarr-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/sonarr.svg | Owner trademark; nominative use only. |
| `radarr` | Radarr | `radarr.svg`, `radarr-light.svg`, `radarr-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/radarr.svg | Owner trademark; nominative use only. |
| `prowlarr` | Prowlarr | `prowlarr.svg`, `prowlarr-light.svg`, `prowlarr-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/prowlarr.svg | Owner trademark; nominative use only. |
| `bazarr` | Bazarr | `bazarr.svg`, `bazarr-light.svg`, `bazarr-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/bazarr.svg | Owner trademark; nominative use only. |
| `lidarr` | Lidarr | `lidarr.svg`, `lidarr-light.svg`, `lidarr-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/lidarr.svg | Owner trademark; nominative use only. |
| `jellyseerr` | Jellyseerr | `jellyseerr.svg`, `jellyseerr-light.svg`, `jellyseerr-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/jellyseerr.svg | Owner trademark; nominative use only. |
| `qbittorrent` | qBittorrent | `qbittorrent.svg`, `qbittorrent-light.svg`, `qbittorrent-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/qbittorrent.svg | Owner trademark; nominative use only. |
| `truenas` | TrueNAS (SCALE mark) | `truenas.svg`, `truenas-light.svg`, `truenas-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/truenas-scale.svg | Mark is the TrueNAS SCALE logo (selfh.st has no generic 'truenas'). iXsystems trademark. |
| `unraid` | Unraid | `unraid.svg`, `unraid-light.svg`, `unraid-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/unraid.svg | Owner trademark; nominative use only. |
| `openmediavault` | openmediavault | `openmediavault.svg`, `openmediavault-light.svg`, `openmediavault-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/openmediavault.svg | Owner trademark; nominative use only. |
| `synology` | Synology | `synology.svg`, `synology-light.svg`, `synology-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/synology.svg | MEDIUM: Synology corporate trademark; nominative use only. |
| `portainer` | Portainer | `portainer.svg`, `portainer-light.svg`, `portainer-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/portainer.svg | Owner trademark; nominative use only. |
| `docker` | Docker | `docker.svg`, `docker-light.svg`, `docker-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/docker.svg | MEDIUM: Docker, Inc. trademark guidelines restrict the whale logo; nominative use only, no modification. |
| `grafana` | Grafana | `grafana.svg`, `grafana-light.svg`, `grafana-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/grafana.svg | Owner trademark; nominative use only. |
| `prometheus` | Prometheus | `prometheus.svg`, `prometheus-light.svg`, `prometheus-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/prometheus.svg | Owner trademark; nominative use only. |
| `nextcloud` | Nextcloud | `nextcloud.svg`, `nextcloud-light.svg`, `nextcloud-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/nextcloud.svg | Owner trademark; nominative use only. |
| `immich` | Immich | `immich.svg`, `immich-light.svg`, `immich-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/immich.svg | Owner trademark; nominative use only. |
| `vaultwarden` | Vaultwarden | `vaultwarden.svg`, `vaultwarden-light.svg`, `vaultwarden-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/vaultwarden.svg | Owner trademark; nominative use only. |
| `gitea` | Gitea | `gitea.svg`, `gitea-light.svg`, `gitea-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/gitea.svg | Owner trademark; nominative use only. |
| `forgejo` | Forgejo | `forgejo.svg`, `forgejo-light.svg`, `forgejo-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/forgejo.svg | Owner trademark; nominative use only. |
| `traefik` | Traefik | `traefik.svg`, `traefik-light.svg`, `traefik-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/traefik.svg | Owner trademark; nominative use only. |
| `caddy` | Caddy | `caddy.svg`, `caddy-light.svg`, `caddy-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/caddy.svg | Owner trademark; nominative use only. |
| `authentik` | authentik | `authentik.svg`, `authentik-light.svg`, `authentik-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/authentik.svg | Owner trademark; nominative use only. |
| `tailscale` | Tailscale | `tailscale.svg`, `tailscale-light.svg`, `tailscale-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/tailscale.svg | Owner trademark; nominative use only. |
| `wireguard` | WireGuard | `wireguard.svg`, `wireguard-light.svg`, `wireguard-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/wireguard.svg | MEDIUM: WireGuard is a registered trademark of Jason A. Donenfeld with a published trademark policy; nominative use only. |
| `unifi` | UniFi | `unifi.svg`, `unifi-light.svg`, `unifi-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/ubiquiti-unifi.svg | MEDIUM: Ubiquiti trademark; nominative use only. |
| `pfsense` | pfSense | `pfsense.svg`, `pfsense-light.svg`, `pfsense-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/pfsense.svg | MEDIUM: Netgate actively enforces the pfSense trademark; nominative use only. |
| `opnsense` | OPNsense | `opnsense.svg`, `opnsense-light.svg`, `opnsense-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/opnsense.svg | Owner trademark; nominative use only. |
| `frigate` | Frigate | `frigate.svg`, `frigate-light.svg`, `frigate-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/frigate.svg | Owner trademark; nominative use only. |
| `node-red` | Node-RED | `node-red.svg`, `node-red-light.svg`, `node-red-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/node-red.svg | Owner trademark; nominative use only. |
| `zigbee2mqtt` | Zigbee2MQTT | `zigbee2mqtt.svg`, `zigbee2mqtt-light.svg`, `zigbee2mqtt-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/zigbee2mqtt.svg | Owner trademark; nominative use only. |
| `mosquitto` | Eclipse Mosquitto | `mosquitto.svg`, `mosquitto-light.svg`, `mosquitto-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/mosquitto.svg | Owner trademark; nominative use only. |
| `esphome` | ESPHome | `esphome.svg`, `esphome-light.svg`, `esphome-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/esphome.svg | Owner trademark; nominative use only. |
| `paperless-ngx` | Paperless-ngx | `paperless-ngx.svg`, `paperless-ngx-light.svg`, `paperless-ngx-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/paperless-ngx.svg | Owner trademark; nominative use only. |
| `syncthing` | Syncthing | `syncthing.svg`, `syncthing-light.svg`, `syncthing-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/syncthing.svg | Owner trademark; nominative use only. |
| `homarr` | Homarr | `homarr.svg`, `homarr-light.svg`, `homarr-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/homarr.svg | Owner trademark; nominative use only. |
| `sunshine` | Sunshine (game-stream host) | `sunshine.svg`, `sunshine-light.svg`, `sunshine-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/sunshine.svg | Stands in for Moonlight/Sunshine: neither selfh.st nor dashboard-icons has a Moonlight mark (checked both repos 2026-11-30). Use monogram for Moonlight. |
| `windows` | Microsoft Windows | `windows.svg`, `windows-light.svg`, `windows-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/microsoft-windows.svg | HIGH: Microsoft's trademark guidelines restrict use of the Windows logo. Consider shipping a neutral Material 'desktop_windows' glyph or monogram instead of the mark. |
| `linux` | Linux (Tux) | `linux.svg`, `linux-light.svg`, `linux-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/linux.svg | Tux was drawn by Larry Ewing with The GIMP; his permission asks that lewing@isc.tamu.edu and The GIMP be acknowledged if someone asks. Linux is a registered trademark of Linus Torvalds. |
| `ubuntu` | Ubuntu | `ubuntu.svg`, `ubuntu-light.svg`, `ubuntu-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/ubuntu.svg | Canonical trademark policy applies; nominative use only. |
| `debian` | Debian | `debian.svg`, `debian-light.svg`, `debian-dark.svg` | https://raw.githubusercontent.com/selfhst/icons/b7abf9bc98f22bd2b29993b6260a4e73fcd32a58/svg/debian.svg | Debian 'Open Use' swirl logo; Debian trademark policy applies to the name. |
| `moonlight` | Moonlight | none | n/a | No mark in either pack. Use the monogram. |

SHA-256 hashes of every downloaded file are in `checksums.sha256`.
