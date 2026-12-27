# Setup

## Install with Obtainium

Obtainium can track the GitHub Release asset `homelabdeck-<version>.apk`. Point it at this repository. Leave prereleases off unless you want beta builds. Filter links with `homelabdeck-\d+\.\d+\.\d+(-(beta|rc)\.\d+)?\.apk$`. After the first signed release, set the expected signing certificate hash to the value published in that release. A mismatch blocks the install.

Check a downloaded APK with AppVerifier by pasting the package name `io.github.heemsec.homelabdeck` and the published SHA-256. Verified Apps can check the same hash only after HomeLab Deck is in its database. Export your settings before uninstalling if a signing key is ever rotated.

## First run

The first launch asks for local-network access on Android 17, then a host that answers at home (a router or NAS), then an optional service. Skip leaves the dashboard empty. HomeLab Deck adapts to any phone or tablet, with extra hinge handling on foldables. A narrow, short, or tabletop window shows a bottom bar. A wide, tall window shows a navigation rail. Settings can choose Dark (the default), Light, or System, and can turn on Material You. Those choices are stored.

Add a service with a real LAN URL. A public URL is refused and listed under Settings → Blocked. A public VPN range is saved only after the confirm control in Settings.

## Local network permission

Android 17 blocks local-network traffic, including a later WebView, for apps that target API 37 until `ACCESS_LOCAL_NETWORK` is granted. The manifest declares it, and the first-run screen requests it. If the user says no, service checks are Unknown, not Down. Official docs treat VPN and cellular as outside that permission. Home detection uses a TCP probe; a connected VPN counts as on-network for checks without that permission.

## Tokens

Integration tokens are not stored yet. When they are, they belong in the Android Keystore, entered on the phone. Do not put tokens in this repository.

## Build from source

See the README. JDK 17 and Android SDK platform 37.2 are required. `./gradlew assembleDebug` writes `app/build/outputs/apk/debug/homelabdeck-debug.apk`.
