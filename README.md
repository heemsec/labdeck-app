# HomeLab Deck

HomeLab Deck is a private homelab dashboard for Android. It runs on the phone and talks to the home LAN. There are no accounts and no analytics. The only optional outside call is a crash report, off unless you turn it on, and only in a build that was given a Sentry address.

The project is generic. Real hosts, addresses, and tokens stay on the device. The example catalog in `app/src/main/assets/template.json` uses `example.lab` and `192.168.1.x` placeholders only.

HomeLab Deck adapts to any phone or tablet, with extra hinge handling on foldables. Two panes appear only when the window is at least 800 dp wide and 480 dp tall. Rotate and resize on any phone or tablet.

## Status

HomeLab Deck is the 1.0 dashboard. It shows live status, history, outage diagnostics, a security checkup, optional LAN discovery during setup, a wall or desk display mode, and an in-app browser with trust-on-first-use pinning. Tools stay on the LAN through LanGate. App lock and screenshot blocking are available. Export and import are passphrase-protected. A home-screen widget, Quick Settings tiles, and shortcuts are included. Optional integrations cover Home Assistant, AdGuard Home, Proxmox, Nginx Proxy Manager, and Uptime Kuma. There is no in-app updater. Install and update with Obtainium, and check the signing-certificate SHA-256 before the first install. The hash is published with the first signed release, after Nick creates the key.

Colors, type, spacing, and shapes live in `app/src/main/java/dev/heems/labdeck/ui/theme/`. The visual spec is `docs/DESIGN.md`. `versionName` is `1.0.0`. The application id is `io.github.heemsec.homelabdeck`. This is a different app from an older `dev.heems.labdeck` build. Install it, then uninstall the old one. Nothing is migrated.

## Requirements

- JDK 17
- Android SDK platform 37.2, build-tools 36.0.0, and platform-tools
- `ANDROID_HOME` pointing at that SDK (or `local.properties` with `sdk.dir`)

`.github/scripts/install-android-sdk.sh` installs those SDK packages under `$ANDROID_HOME`, or under `$HOME/android-sdk` when `ANDROID_HOME` is unset.

## Build locally

```bash
./gradlew assembleDebug lint testDebugUnitTest
```

The debug APK is `app/build/outputs/apk/debug/homelabdeck-debug.apk`.

`assembleRelease` writes an unsigned APK. `bundleRelease` writes an unsigned Play bundle. GitHub release signing happens outside Gradle, in a separate job that reads the `release` environment secrets, creates a draft release with the APK, and stores the signed Play bundle as a workflow artifact. See `docs/SETUP.md` and `docs/PLAY.md`.

The public site drafts live in `docs-site/`. They stay unpublished until the Pages workflow is started by hand after the first signed release. The privacy policy URL is `https://heemsec.github.io/labdeck-app/privacy.html`.

## What stays private

- Checks, the in-app browser, integrations, and tools only reach private addresses, allowed name suffixes, and VPN ranges you add. A public result is blocked and recorded on the device.
- There is no account and no HomeLab Deck server for your lab.
- No ads, analytics, or tracking. Crash reports are optional and off by default.
- Tokens and passwords are encrypted on the device. Android backup is turned off.

## Features

- Live status cards, history, and an in-app browser limited to the allowed network.
- Display mode for a propped-up tablet or phone: large status, clock, and service grid. Keep-awake defaults to while plugged in.
- Optional first-run discovery of common LAN services, with a review step before anything is saved. The same Find services action stays available later.
- Optional import of services already listed by a connected Proxmox, Uptime Kuma, or Nginx Proxy Manager.
- Diagnose a down or slow service with DNS, reachability, port, HTTP, and TLS checks, explained in plain English.
- Run a security checkup of saved services. It reports unencrypted HTTP, certificate problems, and recommended headers, and it can open the affected service.
- Trust-on-first-use certificate pinning, and an option to import a local CA.
- Optional integrations: Home Assistant, Proxmox VE, AdGuard Home, Nginx Proxy Manager, Uptime Kuma, and saved Grafana dashboards.
- Tools that stay on the allowed network: ping, port checks, DNS, HTTP headers, TLS inspection, Wake-on-LAN, and a subnet scan.
- App lock, screenshot blocking, passphrase-encrypted export and import, a blocked-request log, a home-screen widget, Quick Settings tiles, and shortcuts.

## Install with Obtainium

Obtainium can track the GitHub Release asset `homelabdeck-<version>.apk` once a signed release exists. Filter links with `homelabdeck-\d+\.\d+\.\d+(-(beta|rc)\.\d+)?\.apk$`. After the first signed release, set the expected signing certificate hash to the value published in that release. The hash is still a placeholder until then:

```
SHA-256: [PLACEHOLDER: fill in from the first signed release. Do not publish a guessed value.]
```

## License

HomeLab Deck is licensed under the MIT License. Service icons are from selfh.st/icons, licensed under CC BY 4.0.
