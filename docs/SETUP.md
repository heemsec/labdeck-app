# Setup

## Install with Obtainium

Obtainium can track the GitHub Release asset `homelabdeck-<version>.apk`. Point it at this repository. Leave prereleases off unless you want beta builds. Filter links with `homelabdeck-\d+\.\d+\.\d+(-(beta|rc)\.\d+)?\.apk$`. After the first signed release, set the expected signing certificate hash to the value published in that release. A mismatch blocks the install.

Check a downloaded APK with AppVerifier by pasting the package name `io.github.heemsec.homelabdeck` and the published SHA-256. Verified Apps can check the same hash only after HomeLab Deck is in its database. Export your settings before uninstalling if a signing key is ever rotated.

## First run

The first launch asks for local-network access on Android 17, then a host that answers at home (a router or NAS), then an optional way to add services. You can find services on this network, add one yourself, or skip. Finding services does not start until you tap Find services. Nothing is added until you review the list and confirm. Skip leaves the dashboard empty. HomeLab Deck adapts to any phone or tablet, with extra hinge handling on foldables. A narrow, short, or tabletop window shows a bottom bar. A wide, tall window shows a navigation rail. Settings can choose Dark (the default), Light, or System, and can turn on Material You. Those choices are stored.

Add a service with a real LAN URL. A public URL is refused and listed under Settings → Blocked. A public VPN range is saved only after the confirm control in Settings.

Find services is also on Dashboard, Tools, and Settings after setup. It uses the existing /24 scan ports, plus the default ports of Proxmox, Home Assistant, AdGuard Home, Pi-hole, Uptime Kuma, Nginx Proxy Manager, Jellyfin, and Plex. The scan fills a name, group, and bundled icon when it recognizes the service. Addresses come from the host that answered. A new HTTPS certificate is not trusted or saved during discovery.

When Proxmox, Uptime Kuma, or Nginx Proxy Manager is connected, Devices can import services that integration already lists. The saved login is sent only to that integration's address. A guest or monitor with no reported address is shown and left unchecked. Sample data shows a labeled simulated discovery or import with no network access and no writes.

Display mode is on Dashboard, Tools, and Settings. It shows a large health banner, the clock, the last check, any current outage, and a grid of services. Exit display returns to the dashboard. By default the screen stays awake only while the device is plugged in. Settings can keep it awake on battery too, or follow the normal screen timeout. Night-friendly dark styling, pixel shift, and auto-refresh are optional. Auto-refresh uses the existing LAN checks and pauses when the app is locked, away, or without local-network permission. Sample data opens a labeled sample display with no network access and no writes. App lock still hides the display and releases keep-awake.

## Local network permission

Android 17 blocks local-network traffic, including a later WebView, for apps that target API 37 until `ACCESS_LOCAL_NETWORK` is granted. The manifest declares it, and the first-run screen requests it. If the user says no, service checks are Unknown, not Down. Official docs treat VPN and cellular as outside that permission. Home detection uses a TCP probe; a connected VPN counts as on-network for checks without that permission.

## Tokens

Integration tokens are not stored yet. When they are, they belong in the Android Keystore, entered on the phone. Do not put tokens in this repository.

## Build from source

See the README. JDK 17 and Android SDK platform 37.2 are required. `./gradlew assembleDebug` writes `app/build/outputs/apk/debug/homelabdeck-debug.apk`.
