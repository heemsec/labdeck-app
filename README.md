# labdeck-app

LabDeck is a private homelab dashboard for Android. It runs on the phone and is meant to talk only to a home LAN: no accounts, no analytics, and no cloud services.

The project is generic. Real hosts, addresses, and tokens stay on the device. The example catalog in `app/src/main/assets/template.json` uses `example.lab` and `192.168.1.x` placeholders only.

## Status

Phase 1 is the skeleton: Gradle, the design-brief theme, adaptive navigation (bottom bar when folded, rail when unfolded), the privacy manifest, and release CI. Colors, type, spacing, and shapes live in `app/src/main/java/dev/heems/labdeck/ui/theme/`. The visual spec is `docs/DESIGN.md`. Later phases add checks, the in-app browser, history, the list-detail layout, integrations, and tools.

## Requirements

- JDK 17
- Android SDK platform 37.2, build-tools 36.0.0, and platform-tools
- `ANDROID_HOME` pointing at that SDK (or `local.properties` with `sdk.dir`)

`.github/scripts/install-android-sdk.sh` installs those SDK packages under `$ANDROID_HOME`, or under `$HOME/android-sdk` when `ANDROID_HOME` is unset.

## Build locally

```bash
./gradlew assembleDebug lint testDebugUnitTest
```

The debug APK is `app/build/outputs/apk/debug/labdeck-debug.apk`.

Release signing reads `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` from the environment. When they are absent, debug builds still succeed and `assembleRelease` produces an unsigned APK.

A signed release is published on each `v*` tag as `labdeck-<version>.apk`. See `docs/SETUP.md`.
