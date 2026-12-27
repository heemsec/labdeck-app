# HomeLab Deck

HomeLab Deck is a private homelab dashboard for Android. It runs on the phone and talks to the home LAN. There are no accounts and no analytics. The only optional outside call is a crash report, off unless you turn it on, and only in a build that was given a Sentry address.

The project is generic. Real hosts, addresses, and tokens stay on the device. The example catalog in `app/src/main/assets/template.json` uses `example.lab` and `192.168.1.x` placeholders only.

HomeLab Deck adapts to any phone or tablet, with extra hinge handling on foldables. Two panes appear only when the window is at least 800 dp wide and 480 dp tall. Rotate and resize on any phone or tablet.

## Status

HomeLab Deck is the 1.0 dashboard. It shows live status, history, and an in-app browser with trust-on-first-use pinning. Tools stay on the LAN through LanGate. App lock and screenshot blocking are available. Export and import are passphrase-protected. A home-screen widget, Quick Settings tiles, and shortcuts are included. Optional integrations cover Home Assistant, AdGuard Home, Proxmox, Nginx Proxy Manager, and Uptime Kuma. There is no in-app updater. Install and update with Obtainium, and check the signing-certificate SHA-256 before the first install. The hash is published with the first signed release, after Nick creates the key.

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

Release signing reads `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` from the environment. When they are absent, debug builds still succeed and `assembleRelease` produces an unsigned APK.

A signed release is published on each `v*` tag as `homelabdeck-<version>.apk`. See `docs/SETUP.md`.
