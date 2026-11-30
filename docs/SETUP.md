# Setup

These steps are outlines. The flows they describe are not in the Phase 1 build.

## Install with Obtainium

Obtainium can track the GitHub Release asset `labdeck-<version>.apk` published by the `v*` workflow. Point it at this repository and select that asset name. First-run configuration is not implemented yet.

## First run

Not implemented in Phase 1. A debug build opens on Dashboard. Folded and tabletop windows show a bottom bar. A wide, tall window shows a navigation rail. Settings can choose Dark (the default), Light, or System, and can turn on Material You. Those choices last until the process dies.

## Local network permission

Android 17 blocks local-network traffic, including a later WebView, for apps that target API 37 until `ACCESS_LOCAL_NETWORK` is granted. The manifest declares it. Phase 1 does not ask. The onboarding phase must request it and explain why. If the user says no, service checks are Unknown, not Down. Official docs treat VPN and cellular as outside that permission; the checks engine will account for that when it exists.

## Tokens

Integration tokens are not stored yet. When they are, they belong in the Android Keystore, entered on the phone. Do not put tokens in this repository.

## Build from source

See the README. JDK 17 and Android SDK platform 37.2 are required. `./gradlew assembleDebug` writes `app/build/outputs/apk/debug/labdeck-debug.apk`.
