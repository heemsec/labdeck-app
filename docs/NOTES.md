# Notes

Phase 1 notes. Later phases add a section per component as that component lands.

## Deviations from SPEC.md

`docs/DESIGN.md` is the visual source of truth. These are the places Phase 1 does not follow the spec literally. Privacy and LAN-only rules are unchanged except the permission amendment below.

1. **Navigation.** The spec says a bottom bar in every posture. Phase 1 uses `NavigationSuiteScaffold`: a bar when the window is narrow, short, or tabletop, and a rail otherwise. Expanded width stays a rail, not a drawer. Checked against [Build adaptive navigation](https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation), which describes that same split. List-detail panes stay for a later phase.
2. **Light theme.** The spec says dark by default, with optional Material You. Dark is still the default. Settings can also choose Light or System. The choice is not saved yet.
3. **Material You does not recolor status.** Dynamic color may replace primary, secondary, tertiary, and the surface and outline roles. `error*` is copied back from the fixed scheme. `LabDeckStatus` is a separate composition local and does not change when Material You is on. Design brief §4.4 and §18.6.
4. **Bundled type.** The spec forbids font downloads and does not name a face. UI type is Manrope. Data type is IBM Plex Mono. Both are in the APK with their OFL files. Google Fonts ships Manrope as one variable file; the four weights are registered from that file. The font is not modified, so the name stays Manrope.
5. **`ACCESS_LOCAL_NETWORK`.** Spec §2.9 listed four permissions. Official Android 17 docs require a fifth for this target SDK. See Manifest and privacy below.
6. **`configChanges` on `MainActivity`.** Folding changes screen size and layout. Declaring `screenSize|smallestScreenSize|screenLayout|orientation|density|keyboardHidden` keeps the activity alive so a later WebView is not recreated. Compose still recomposes. From `docs/research/feasibility.md` §6.9, and appropriate now.
7. **Library signature permission removed.** `androidx.core` merges `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. It is not in the allowed list. The manifest removes the permission and the uses-permission with `tools:node="remove"`.

Not in this phase, on purpose: the first-run studio, the fleet strip, dashboard search, service-logo packs, and live checks of `template.json`.

## Look

Purpose: the design-brief shell. Screens read tokens. They do not carry hex values.

Key files, all under `ui/theme/`, plus `docs/DESIGN.md`:

- `Color.kt` — dark and light schemes from seed `#6D5CDE`, and `LabDeckStatus` (up, slow, down, unknown). Away will reuse unknown.
- `Type.kt` — the brief's scale. `LabDeckType` holds `dataLarge`, `dataMedium`, and `dataSmall` in IBM Plex Mono with `tnum` and `zero`.
- `Design.kt` — `space0` through `space12`, plus the 20dp `LabDeckLargeIncreased` shape. Material shapes are 4, 8, 12, 16, and 28dp.
- `Theme.kt` — dark, light, or system, then an optional Material You pass that locks error colors.

Decisions:

- Default mode is Dark, not System, so a phone in light mode still opens dark.
- Material You follows the same dark/light choice. It is off by default.
- Settings cards use a 1dp `outlineVariant` hairline and the 20dp shape. No shadow.
- Empty tabs stay honest ("will show up here") and use Headline Small, Body Large, and a 48dp brand disc. The reading width is capped at 420dp.
- Navigation icons are bundled Material Symbols, outlined at weight 400, filled only when selected. Source and Apache notice: `third_party/material-symbols/NOTICE`.

Gotchas:

- `LabDeckDesign.status` does not follow Material You. Callers that paint Up or Down must use it, not `colorScheme.primary` or `colorScheme.error` alone. Error is locked too, and it matches the down container in dark mode.
- A session with Material You on ignores edits to `LabDeckColors` until the switch is off.

## App shell

Purpose: one activity, four destinations, and a theme the rest of the app can sit in.

Key classes:

- `LabDeckApplication` owns `AppContainer`.
- `AppContainer` holds the application context.
- `MainActivity` turns on edge-to-edge and provides the container. `configChanges` is set so a fold does not recreate it.
- `LabDeckRoot` keeps the destination, theme mode, and Material You switch in `rememberSaveable`, and hosts `NavigationSuiteScaffold`.
- `Destination` is the destination list. `DestinationTest` locks the four names from the spec.

Decisions:

- Theme mode and Material You are not persisted. DataStore is a later phase.
- System-bar icon color follows the background luminance, so light mode gets dark icons.
- The suite type uses `currentWindowAdaptiveInfoV2` and breakpoint checks. The older size-class enums are deprecated in this library.

Gotchas:

- `rememberSaveable` stores enum names, not the enums.
- `navigationSuiteItems` is not a composable scope. Resolve strings inside `label` and `icon`.
- `LabDeckTheme` walks the context chain to find the activity window. A preview that is not attached to an activity skips that step via `isInEditMode`.

## Manifest and privacy

Purpose: the hard rules that have to be true before any feature exists.

What is set:

- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `USE_BIOMETRIC`, and `ACCESS_LOCAL_NETWORK`.
- `android:allowBackup="false"`.
- `dataExtractionRules` excludes root, file, database, sharedpref, and external for both cloud backup and device transfer. `backup_rules.xml` does the same for the older full-backup format.
- Network security config permits cleartext and trusts system CAs only.
- `android.webkit.WebView.EnableSafeBrowsing=false` and `android.webkit.WebView.MetricsOptOut=true`.

`ACCESS_LOCAL_NETWORK` was checked against the official pages, not only `docs/research/feasibility.md`:

- [Local network permission](https://developer.android.com/privacy-and-security/local-network-permission)
- [Behavior changes for apps targeting Android 17](https://developer.android.com/about/versions/17/behavior-changes-17)
- [Manifest.permission.ACCESS_LOCAL_NETWORK](https://developer.android.com/reference/android/Manifest.permission#ACCESS_LOCAL_NETWORK)

Those pages say the permission was added in API 37, it is dangerous, and apps targeting 37 or higher are blocked from local-network traffic until it is granted. The block sits under sockets, so OkHttp and WebView inherit it. This project compiles against stable platform 37.2 and targets 37, so the rule applies. The permission is declared and not requested. The onboarding phase must ask for it, with a short reason. If the user denies it, checks are UNKNOWN, not DOWN. The reference defines a local network as a broadcast-capable interface such as Wi-Fi or Ethernet, and excludes cellular and VPN. That exception belongs to the checks engine, not this shell.

Decisions:

- No network call exists in this phase, so nothing can leave the device yet. `LanGate` is Phase 2. Until then, cleartext is a platform permission, not an open client.
- A user-installed CA is not a trust anchor. Importing a local CA is a later, scoped feature.
- WebView metadata is present before any WebView, so a later browser cannot miss it.
- `POST_NOTIFICATIONS` and `ACCESS_LOCAL_NETWORK` are declared and not requested. Both prompts belong with onboarding.

Gotchas:

- On API 31 and above, `dataExtractionRules` overrides `allowBackup`. Both are set, and the rules exclude every domain, so a later edit that flips `allowBackup` still does not export app data.
- `enableOnBackInvokedCallback` is marked `tools:targetApi="33"`. API 31 and 32 ignore it.
- Launcher icons stay in `mipmap-anydpi-v26`. Moving them to `mipmap-anydpi` makes aapt drop the adaptive icon, so `app/lint.xml` ignores `ObsoleteSdkInt` for that folder only. The artwork is Pulse-L: a vector foreground, a gridded background, and a white monochrome glyph. Preview PNGs are not in the app.
- Lint `InsecureBaseConfiguration` is suppressed on the cleartext base config. That warning is the platform rule we are deliberately not following yet. Do not delete the suppression without adding LanGate.
- After a dependency change, read the merged manifest. Anything other than the five permissions above gets `tools:node="remove"` unless a later phase writes down why it has to stay.

## Template

Purpose: a sample catalog the phone will copy from. It is not loaded yet.

The file is `app/src/main/assets/template.json`. Groups are Server, Monitoring, Network, Home, and Desktop. Hosts are `example.lab` and `192.168.1.x` only. There are no tokens, ports, or real names.

## Build and release

Purpose: a debug build that works with no secrets, and a tag build that signs when secrets exist.

Key files: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `.github/workflows/ci.yml`, `.github/workflows/release.yml`, `.github/scripts/install-android-sdk.sh`.

Decisions:

- Versions are the stable releases current on 2026-11-30: AGP 9.5.3, Kotlin 2.4.21, Gradle 9.9.3, Compose BOM 2026.11.01, compileSdk 37.2, targetSdk 37, minSdk 31. Platform 37.2 on this machine is a stable minor (`PreviewSdkInt=0`).
- AGP 9 compiles Kotlin itself. The Compose compiler plugin is what pins Kotlin to 2.4.21. The `kotlin-android` plugin is not applied.
- Google's Maven repository is limited to Android and AndroidX groups. Other artifacts come from Maven Central.
- The release APK name is `labdeck-<version>.apk`, where `<version>` is the git tag with the leading `v` removed. `versionName` in the manifest is `0.1.0` until a later phase cuts 1.0.0.
- Unsigned `assembleRelease` is allowed locally. The tag workflow refuses to run when any signing secret is missing, so a tag cannot publish an unsigned APK by accident.

Gotchas:

- `sdkmanager` in command-line tools 15859902 prints a deprecation warning and still installs packages. The script depends on that behavior.
- `local.properties` is gitignored. CI uses `ANDROID_HOME` from the install script.
