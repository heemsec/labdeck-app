# Notes

Phase 1 notes. Later phases add a section per component as that component lands.

## Deviations from SPEC.md

`docs/DESIGN.md` is the visual source of truth. These are the places Phase 1 does not follow the spec literally. Privacy and LAN-only rules are unchanged except the permission amendment below.

1. **Navigation.** The spec says a bottom bar in every posture. Phase 1 uses `NavigationSuiteScaffold`: a bar when the window is narrow, short, or tabletop, and a rail otherwise. Expanded width stays a rail, not a drawer. Checked against [Build adaptive navigation](https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation), which describes that same split. List-detail panes stay for a later phase.
2. **Light theme.** The spec says dark by default, with optional Material You. Dark is still the default. Settings can also choose Light or System. The choice is not saved yet.
3. **Material You does not recolor status.** Dynamic color may replace primary, secondary, tertiary, and the surface and outline roles. `error*` is copied back from the fixed scheme. `LabDeckStatus` is a separate composition local and does not change when Material You is on. Design brief §4.4 and §18.6.
4. **Bundled type.** The spec forbids font downloads and does not name a face. UI type is Manrope. Data type is IBM Plex Mono. Both are in the APK with their OFL files. Google Fonts ships Manrope as one variable file; the four weights are registered from that file. The font is not modified, so the name stays Manrope.
5. **`ACCESS_LOCAL_NETWORK`.** Spec §2.9 listed four permissions. Official Android 17 docs require a fifth for this target SDK. See Manifest and privacy below.
6. **`configChanges` on `MainActivity`.** Rotation, split-screen, and resize change screen size and layout on any phone or tablet. Declaring `screenSize|smallestScreenSize|screenLayout|orientation|density|keyboardHidden` keeps the activity alive so a later WebView is not recreated. Compose still recomposes. From `docs/research/feasibility.md` §6.9, and appropriate now.
7. **Library signature permission.** Phase 1 removed `androidx.core`'s `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. That was wrong. Phase 2 puts it back. See Phase 2 below.

Phase 1 left out, on purpose: the first-run studio, the fleet strip, dashboard search, service-logo packs, and live checks of `template.json`. Phase 2 adds a short first-run, the fleet strip, and the logo pack. Search is still later.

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

- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, and `ACCESS_LOCAL_NETWORK`. `USE_BIOMETRIC` stays out until Phase 7, which is the first place that asks for it.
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
- Launcher icons stay in `mipmap-anydpi-v26`. Moving them to `mipmap-anydpi` makes aapt drop the adaptive icon, so `app/lint.xml` ignores `ObsoleteSdkInt` for that folder only. The artwork is rack 1: an open-frame rack on a sky gradient, with a white monochrome glyph for themed icons. Preview PNGs are not in the app.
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
- The release APK name is `homelabdeck-<version>.apk`, where `<version>` is the git tag with the leading `v` removed. The application id is `io.github.heemsec.homelabdeck`. Kotlin packages stay `dev.heems.labdeck`. `versionName` is `0.2.0`. This is a different app from the old `dev.heems.labdeck` build. Install it, then uninstall the old one. Nothing is migrated.
- Unsigned `assembleRelease` is allowed locally. The tag workflow refuses to run when any signing secret is missing, so a tag cannot publish an unsigned APK by accident.

Gotchas:

- `sdkmanager` in command-line tools 15859902 prints a deprecation warning and still installs packages. The script depends on that behavior.
- `local.properties` is gitignored. CI uses `ANDROID_HOME` from the install script.

## Phase 2 — LanGate, checks, dashboard

Purpose: one gate in front of every LAN request, a Room catalog, and a dashboard that shows what that gate allowed.

### LanGate decisions

These override the earlier PHASE2 brief where they differ. The contract is `app/src/test/resources/langate-vectors.json` (v2: 235 gate vectors, 56 config vectors, 19 editor vectors). `LanGateVectorTest` loads that file.

1. **fe80::/10 is blocked**, same as 169.254/16, with `BLOCKED_LINK_LOCAL_V6`. A VPN CIDR cannot turn it back on. mDNS names that only answer with fe80 stay unreachable. The brief's "allow fe80" line does not apply.
2. **VPN networks are a list of up to four CIDRs**, either family. Anything broader than /8 (IPv4) or /16 (IPv6) is rejected. Validation order is count, then each entry (with its index), then duplicates after canonicalising, then overlaps inside one family.
3. **A public VPN CIDR is not saved until the user confirms it.** The validator returns `WARN_CONFIRM_REQUIRED` / `PUBLIC_RANGE_UNCONFIRMED`. After confirmation it is `VALID` and keeps the `PUBLIC_RANGE` warning. Settings shows that confirmation. Confirming does not override an invalid entry.
4. **Default suffixes are `lab`, `home.arpa`, and `internal`.** Users can add more. `.local` is not a default, because it needs mDNS.
5. **A suffix matches subdomains only.** `lab` does not match the bare name `lab`.
6. **There is no public-suffix list.** A single-label suffix has to be on a small allowlist (`lab`, `internal`, `local`, `lan`, `home`, `localdomain`, `corp`, `intranet`, `private`, `test`). Anything else, such as `com`, is rejected. A two-label suffix other than `home.arpa` is accepted with `BROAD_SUFFIX`. `nip.io`, `sslip.io`, and the other wildcard-DNS names are accepted with `WILDCARD_DNS_SERVICE`. Resolve-then-check still blocks public answers, so those suffixes cannot widen access past the LAN. Residual risk: someone else's name under a broad suffix that points at a private IP is allowed, and that IP was already reachable by address.
7. **The editor prefixes `https://` when the scheme is missing, and shows that string before save.** `host:port` is not treated as a scheme. An explicit `http://` stays. The normaliser also lowercases the scheme and host, brackets a bare IPv6 address, drops a zone id, and adds `/` when the path is empty. LanGate itself still rejects schemeless input.

Other gate rules pinned by the vectors: unwrap `::ffff:` before the deny list; do not unwrap NAT64, 6to4, Teredo, or IPv4-compatible `::a.b.c.d`; CGNAT 100.64/10 needs a VPN CIDR; strict dotted-quad IPv4 only; userinfo, backslashes, authority percent-encoding, and URL zone ids block; schemes are http, https, ws, and wss; dns mode keeps the allowed answers and webview preflight blocks if any answer is not allowed; verdicts are not cached.

Blocked attempts are stored as `reasonCode` (the enum name) on `BlockedRequest`.

### Known gap

WebView preflight blocks a dual-stack host whose AAAA answer is global or link-local, even when the A answer is private. Adding the ISP IPv6 prefix as a confirmed VPN CIDR covers the global case. Link-local answers stay blocked. WebSockets are not covered; a later phase may add the loopback relay from `docs/research/feasibility.md` §6.1. This phase has no WebView.

### Data

Room database `labdeck.db`, schema version 1, `exportSchema = false`. Tables follow SPEC §4: Service, Device, CheckResult, CertPin, BlockedRequest. `Service.failureStreak` is an extra column so the two-failure rule survives process death. `CertPin` stays the simple row (`host`, `sha256`, `approvedAt`, `notAfter`). Phase 3 may replace it. Nothing writes pins yet.

DataStore name `labdeck` stores theme, Material You, onboarding, the home probe, the VPN list, whether a public range was confirmed, and suffixes. Theme is applied in `MainActivity` before `super.onCreate`, using `Theme.LabDeck.Light` when the saved mode is light, so the first content frame is not the dark window. The splash from the manifest theme can still be dark for one frame.

`template.json` is an editor example only. Saving one of its URLs unchanged is refused, and those hosts are not checked.

### Checks

HTTP is a timed GET. A code below 500 is up. TCP connects to the address LanGate already allowed. REACH uses an explicit port when the URL has one, otherwise a short `isReachable` and then ports 80 and 443. Home means the probe host accepts TCP/80 or TCP/443 after the gate. VPN is `TRANSPORT_VPN` from `ConnectivityManager`, which needs only `ACCESS_NETWORK_STATE`.

Away, or a denied local-network permission, is UNKNOWN and does not add to the failure streak. Two failures at home become DOWN. Latency over the service threshold is SLOW. The dashboard refreshes every 30 seconds while it is visible, and pull-to-refresh runs the same pass. `HA_ENTITY` is stored and reported as Unknown with "Integration checks are not in this build"; it does not count as a failure.

Onboarding asks for `ACCESS_LOCAL_NETWORK` on API 37 and up, then a probe host, then an optional first service. Skipping is allowed. Below API 37 the permission does not exist and is treated as granted. Denial leaves checks Unknown.

### Icons and review fixes

49 selfh.st icons are bundled as vector drawables (CC BY 4.0, modified by the conversion). The Windows logo is not included; that service uses the Material `desktop_windows` glyph. Attribution is in About and in `third_party/selfh-st/`.

Phase 1 review items folded in here:

- The AndroidX signature permission is restored. `ContextCompat.registerReceiver` needs it below API 33. It is an internal signature permission, not a user-facing extra.
- `ProfileInstallReceiver` stays exported with `DUMP`. That is baseline-profile wiring.
- Release CI runs lint and unit tests before `assembleRelease`, and fails when `versionName` is not the tag without the leading `v`.
- Light `surfaceTint` is `#5B49CB`. Dark stays `#C7BFFF`.
- Material You copy says it follows Dark, Light, or System and only restyles brand and surfaces.
- Every Material type role uses Manrope. Data styles stay IBM Plex Mono.
- About names the OFL fonts, Material Symbols (Apache 2.0), and the modified selfh.st icons, and points takedown requests at a GitHub issue titled Takedown.
- CI checksums the command-line tools zip before unzip. Actions are pinned by commit SHA with a version comment.
- CI runs on pull requests and on pushes to `main` and `v*` tags, and cancels a stale run. The Pulse-L shape stays. Its background is graphite and the mark is `#A99BFA`.
- Colors are Graphite (`docs/DESIGN.md` §4). `surfaceTint` is transparent so the greys do not pick up a violet elevation tint. Material You is still off unless the user turns it on.
- A denied local-network permission does not force Unknown while a VPN is connected. VPN traffic is outside that permission. `vpnActive()` is any VPN transport, not a check that the tunnel is the saved homelab CIDR.
- Template addresses in `192.168.1.0/24` are not a save blacklist. Only a host of `example.lab` skips live checks.

## Phase 3 — browser and pins

Pins are per host and port. The default is an exact SHA-256 of the leaf. A renewal that keeps the same SPKI is stored as `AUTO_RENEWED_SAME_KEY` and announced with a banner. A different key is a mismatch: the pane shows both fingerprints and Approve / Reject. Reject leaves the old pin in place.

An imported CA is accepted only when `basicConstraints` says it is a CA. The path is ordered by signature, not by subject name, then checked with `CertPathValidator`. That is what stops the evil-CA fixture, whose name matches the real root and whose key does not. The CA applies only after LanGate has allowed the host.

WebView privacy meta-data from Phase 1 stays. JavaScript is on. Third-party cookies, file access, and content access are off. There is no `addJavascriptInterface`. Navigation off the allowlist is blocked and logged. Copy link is immediate. The system browser opens only after a second confirm.

Cookie isolation uses `androidx.webkit` profiles named `svc-<id>` when the device WebView supports them. Older WebViews share one cookie jar. About does not yet print the WebView version.

Without the loopback relay, WebSockets and WebRTC are not seen by LanGate. A page can open a socket only after its own navigation was allowed. Service workers on a self-signed host do not get a cert callback, so offline or PWA behavior on those hosts will fail. The relay stays off (`LanGateRelay.ENABLED_BY_DEFAULT` is false) until Nick runs P-3 on the Fold and the WebView answers proxy 407s for pages and WebSocket upgrades. Tools shows that status. Do not flip the saved switch expecting a proxy; this build does not open the port.

Android 17 Certificate Transparency applies to the platform trust manager. Leaf pins and imported CAs do not go through that manager, so a private or self-signed certificate is not failed for lacking a public CT log. The network security config leaves CT at that default and does not add `certificateTransparency` or an extra trust anchor.

`base-config` sets `<domainEncryption mode="disabled"/>`. That stops platform ECH GREASE on target 37. OkHttp is not given `AndroidDns` or `DnsOverHttps`, so it does not enable ECH either. `LanDns` remains the only resolver. The probe omits SNI for IP literals, including IPv6. Hostname checks use OkHttp's verifier, which covers a single-label wildcard and IP canonicalization.

Phase 6, not this build: the Sunshine confirm-up default port is 47989, and the user can edit it.

## Phase 4 — history, alerts, and the Services launcher

The rollup and the alert state machine live in `HistoryModel` and are checked against all 60 vectors. `check_results` no longer stores `certNotAfter`. Migration 3 to 4 drops that column. The pin record keeps the certificate end date.

Quiet hours, the flap guard, and same-day cert escalation decide what `StatusWorker` posts. Quiet alerts are silent, not dropped. A recovered alert uses a 6 hour timeout. Same-key renewal stays on its own low-importance channel. Settings asks for notification permission with that rationale, and shows Open settings if it is denied.

`StatusWorker` is periodic WorkManager work, 15 minutes, connected network, no foreground service, and it does not call `retry()`.

Services is a top-level destination. Search, grouping, favorite order, column counts, and the LanGate launch decision are plain functions with unit tests. The grid choice is `services_grid` in DataStore. The static shortcut id is `services`. Phase 5 still owns the widget and the Quick Settings tile.

Nick's icon order is user image, then the bundled selfh.st mark, then a favicon cached from that service on the LAN, then the monogram. The editor can pick a photo, a bundled key, or the monogram, and Fetch icon reads only `/favicon.ico` on that service after LanGate allows the host. The read stops at 256 KB, and decode checks the dimensions before allocating pixels. A WebView icon is saved only when the page host is the service and LanGate allows it. Favicon files are removed when the service is deleted or its host changes.

History shows three windows: 24 hours from `check_sample`, 90 days from `check_hourly`, and 12 months from `check_daily`. The daily tier is still kept for 400 days. `check_results` stays as the latest-status table the dashboard reads. Maintenance runs at most once an hour, deletes raw rows older than the cutoff instead of binding every kept timestamp, and a database over 64 MB keeps only 3 days of raw samples. A failure there does not fail the check pass.

Quiet hours with the same start and end are off, not a full day. Tapping a status notification opens that service's history. Search tags are a comma-separated field on the service.

Deferred to Phase 5: a real TLS handshake test for the pinned client (S4), and `WebView.clearSslPreferences` plus a Certificates screen (S7). Two panes at 800 dp by 480 dp stay in Phase 5 as well.

## Phase 6 — integrations

Each integration is its own package behind `Wire`. `GatedWire` runs LanGate, the plain-HTTP opt-in, and the pinned client before any bytes leave. Home Assistant, Proxmox, and Nginx Proxy Manager secrets are stored as `origin` plus the secret, and a changed origin is not sent the old secret. Devices can opt in to plain HTTP for that origin and can pin the certificate. Uptime Kuma heartbeat codes are mapped in `KumaStatusMap`: 0 down, 1 up, 2 pending, 3 maintenance. The page is Down if any monitor is down, otherwise Pending, otherwise Maintenance, otherwise Up. Pending shows an amber "checking" badge and maintenance a blue "planned" badge. Neither adds to the down total and neither raises an alert. That is the default; change it in `KumaStatusMap`. Failures are `CallResult.Failed` and do not crash the screen. Tokens live in `SecretBox` and are masked in the fields. Home Assistant wakes a PC by `wake_on_lan.send_magic_packet` with `broadcast_address` set to that PC's IP, then watches the configured entity for up to 90 seconds. AdGuard status, stats, and pause reuse the Pause tile login and `protectionJson`. Proxmox is read-only until a separate power token is saved, and each power action confirms first. Nginx Proxy Manager logs in with `POST /api/tokens` and shows the proxy-host count and the soonest `expires_on`. Uptime Kuma's public heartbeat JSON is a second opinion. Grafana is a list of dashboard URLs. SPEC rule 8: the network security config permits cleartext, and code enforces it.

## Phase 5 — panes, widget, tile, shortcuts

Two panes only when the window is at least 800 dp wide and 480 dp tall, and not tabletop. That is the window size, not a 600 dp or 840 dp class breakpoint. `rememberLabDeckPaneDirective` copies that choice onto a `PaneScaffoldDirective` measured from `LocalWindowInfo.containerSize`. With no hinge, the list and detail panes split the width after the rail and the 24 dp gap evenly, and each pane stays at least 320 dp when the window allows it. A vertical separating hinge, when Jetpack WindowManager reports one, moves that boundary to the hinge and widens the gap so content avoids it. Until that window layout info arrives, the layout stays one pane. Tabletop stays one pane, and the navigation bar uses that same choice. LabDeck adapts to any phone or tablet, with extra hinge handling on foldables. A single-pane browser covers the list; back goes through WebView history first, then closes the detail. The navigation suite stays a bar when the window is narrow, short, or tabletop, and a rail otherwise.

The list and the open service share one `BrowserSessions` WebView held by the activity, with the activity context only while it is attached. Rotation and resize keep that visible view and do not call `loadUrl` again. The open detail, the editor fields, and the tile setup fields except the AdGuard username and password are saveable, so they survive a configuration change. Closing the browser, or leaving Dashboard and Services for another tab, destroys the view. The next open checks the certificate again. A profile that is still loaded at erase is deleted on the next cold start, before any WebView. The browser is detail only on Dashboard and Services. A single-pane browser hides the navigation bar. Back still walks WebView history before it closes the detail.

The Glance widget reads services, the latest results, and the check phase. Away follows the same home, VPN, and permission flags as the dashboard. A 110 dp-tall widget shows the header only, so the 250×110 size does not clip rows. Taps open the app or a service through `ShortcutEntryActivity`, with a service id and no URL. Status colors are day and night pairs that clear 4.5:1 on both surfaces. The config activity starts cancelled, preloads the pick, scrolls, and returns `RESULT_OK` with `EXTRA_APPWIDGET_ID`. Picks are stored per widget id. Checks and the 15-minute worker call `updateAll`.

Quick Settings has three tiles. Open LabDeck is always available. Wake a device and Pause ad blocker are `android:enabled="false"` until Settings saves a valid setup, then the component is enabled. Wake sends a UDP magic packet to the address LanGate already resolved, with no second lookup. The tile wakes a device the user saved. Pause calls AdGuard Home `POST /control/protection` through LanGate and the pinned client, and only a 2xx response counts as paused. The login is stored for one scheme, host, and port. Plain HTTP is sent only when that service has "Allow plain HTTP login for this service" turned on. The network security config permits cleartext for every host. LanGate and the per-origin login opt-in enforce plain HTTP in code, which matches SPEC rule 8. The username and password live in a Tink keyset whose master key is in Android Keystore, and they are not written to logs. No new permission was added.

Static and dynamic shortcuts go through the non-exported `ShortcutEntryActivity`. It is the only writer of `PendingEntryStore`. `MainActivity` accepts that entry only when the launch carries the in-process token, and a launch without the token calls `drop()`. Notification taps use the trampoline too. The store is locked. There is no app lock until Phase 7, so `drop()` is not a cancelled unlock. Favorites are synced when the process starts and after save, delete, and reorder.

Settings has Certificates and Erase all data. About shows the version, Privacy policy, and Terms. There is no Support row and no in-app mailto. `heems.sec@gmail.com` is only on those two pages, from `Brand.SUPPORT_EMAIL`. The dashboard tagline is `Brand.TAGLINE` ("Your homelab, at a glance."). An empty tagline is not shown and leaves no gap. The only About footnote is "No ads. No tracking. Your data stays on this device." Erase clears Room, DataStore, icon files, the Tink secret box and Keystore aliases, each `svc-*` WebView profile, posted notifications, dynamic and pinned shortcuts, the widget picks, in-memory pins and clients, and WorkManager jobs, then restarts into onboarding. The confirmation text is `ERASE`.

WorkManager stays for the 15-minute checker. Its foreground-service permission and `SystemForegroundService` are removed from the merged manifest. CI runs `.github/scripts/check-no-foreground-service.sh` after `processReleaseMainManifest`. Push CI is limited to `main`. Pull requests still run CI.

`versionCode` stays 2 until Phase 8. The offline Robolectric jar name is read from the Robolectric 4.16 `DefaultSdkProvider` constants, and tests stay on SDK 34.

Device checks still open: rotate and resize on any phone or tablet, a non-exported shortcut on One UI, and the tile subtitle on a real quick-settings panel. The two-pane layout is still a row driven by the pane directive, not `NavigableListDetailPaneScaffold`.

## Phase 7 — tools and security

Nick approved the crash-reporting defaults on 2026-12-12: the official Sentry SDK, ANR reports on, device manufacturer and model kept, exception messages scrubbed rather than dropped, and the US ingest host on HTTPS without a pin. Reporting stays off unless the person turns it on. A debug build's `SENTRY_DSN` is empty. A release build reads `LABDECK_SENTRY_DSN` or `labdeck.sentryDsn` and fails if the value is set but is not the US ingest form. The official tag build reads `LABDECK_SENTRY_DSN` from the `release-build` environment and fails if that secret is missing. That environment has no required reviewer. Signing keys stay in `release`, so a tag needs one approval. Pull request CI does not receive the DSN. Crash reporting stays off by default. The approved SPEC wording is in `SPEC.md`.

AndroidX Biometric 1.1.0 also merges `USE_FINGERPRINT`. The app declares AndroidX Fragment 1.8.9 so `FragmentActivity` accepts the request codes Activity Result generates. Biometric 1.1.0 otherwise resolves Fragment 1.2.5, which rejects codes above 16 bits and crashes permission prompts plus backup export and import. WorkManager already merged `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED`. SPEC lists `USE_BIOMETRIC` and `USE_FINGERPRINT`. Tools normalize a target, ask LanGate, and connect only to `connectIps`. Tools check the local-network permission first, keep the last 10 targets, query DNS record types, ping up to 10 echoes, scan a /24 with 32 probes and a 90 second stop, and confirm before Wake. Default ports live in `assets/tools-defaults.json`. The blocked log stores host, port, reason, and source, drops a full URL, coalesces repeats for 10 minutes, caps new rows at 100 per minute, and keeps at most 5,000 rows or 30 days. Settings can filter the log and open a detail sheet. App lock uses AndroidX Biometric 1.1.0 with `BIOMETRIC_STRONG` or `DEVICE_CREDENTIAL`. The app starts locked, locks on screen off, and the re-lock timeout is adjustable. Turning the lock on while the app is open does not lock the current screen until the next background or foreground cycle. `FLAG_SECURE` is off by default. Block screenshots can turn it on. It stays on while an export passphrase, a typed token, or a typed password is on screen. Export asks for the passphrase twice, reads the file back, and asks for authentication before tokens are included. Import validates LAN suffixes, can skip pins, and never turns the lock or screenshot block off. Export uses Argon2id and AES-256-GCM. The unit suite checks reader, writer, and KDF vectors up to 64 MiB, the database round trip, `beforeSend`, and all 37 scrub vectors.

## Phase 8 — polish and release prep

`versionName` is `1.0.0` and `versionCode` is `1000099`. The formula is `MAJOR*1000000 + MINOR*10000 + PATCH*100 + S`, with `S` 99 for a final release. The GitHub asset stays `homelabdeck-<version>.apk`, which SETUP already documents. The design note's `labdeck-` asset name was not adopted, so existing Obtainium instructions stay true.

Sample data is a Settings switch. It observes the setting, shows the placeholder catalog with sample statuses even when saved services exist, and does not change saved data. Background checks, rechecks, the widget, and the Services tab follow that mode, and tapping a sample card shows the placeholder address without opening the network. A widget or shortcut `demo-N` id opens the Services list and never starts the browser or a network check. Sample dashboard sparklines do not open History. The release workflow builds an unsigned APK and Play bundle, reads `LABDECK_SENTRY_DSN` only on the tag build, installs build-tools 36.0.0 in the signing job, and accepts a correctly signed APK with scheme v2 or v3. apksigner 36 signs this minSdk 31 APK with v3. Verification still rejects unsigned, tampered, wrong-key, and v1-only APKs. The AAB is signed with the upload key and must have exactly one matching signer, no unsigned entries, and a certificate different from the APK signer. The certificate SHA-256 is written into a draft release. The signed AAB is a workflow artifact, not a GitHub release asset. Unsigned APK and AAB artifacts are kept for 1 day. A beta or rc tag is marked prerelease. A rerun updates an existing draft and refuses to overwrite a published release. Nick creates the keys himself. The runbook is `docs/PLAY.md`. The recommended Play setup is the same app-signing key as GitHub releases, imported with PEPK, plus a separate upload key. The public site drafts live in `docs-site/`. The Pages workflow is manual-only and stays unpublished until the first signed release. Nothing in this phase tags, publishes, enables Pages, or uploads a release.

A LanGate refusal that arrives as `UnknownHostException` starting with `Blocked` is reported as blocked, not as a missing host name. Fixture cases for local-network denial, Kuma `/metrics`, scrubbing, TLS pins, and wake scenarios now assert behavior. The gated-client script rejects an import alias of `OkHttpClient` or `WebView`.

CI now runs on `ubuntu-24.04`, validates the Gradle wrapper, pins Temurin 17.0.21, and runs release unit tests. It fails if the app asks to install packages, names GitHub as an update host, or the merged permission set drifts. The release workflow pins the artifact actions, writes the changelog section into a draft release, and does not publish. Service cards expose one TalkBack description with the name, status word, and latency.

Release builds minify and shrink with R8. Names are kept so crash frames stay readable. Still deferred: baseline profiles, dependency verification metadata, the reproducible double-build gate, Moonlight after a wake timeout, and the older UI nits (Unencrypted wording, NPM login fields, Proxmox first node only, Kuma page-wide verdict, one Grafana profile). Import now restores devices and custom CA files. A service whose URL fails the LAN check keeps its name and stores `needsAttention` separately. The blocked log stores a count; a separate first-seen column is not stored. The helper `labdeck-` asset name was not adopted.

The lock screen and dashboard were checked again before release. `MaterialTheme` does not set `LocalContentColor`, so lock-screen text stayed black until `LabDeckTheme` wrapped content in a `Surface`. The lock screen keeps hiding every other destination, and it scrolls so Unlock stays reachable on a short window or at a large font. On a window 600 dp or wider, the lock content is centered horizontally. The dashboard tagline stays "Your homelab, at a glance." Away is shown once, and the header chips count Down, Slow, Unknown, and Up instead of repeating one chip per service. Service cards top-align the icon and show the full name. On a narrow list pane or a font scale of 1.3 or higher, the status chip moves under the name. Navigation labels follow the system font scale and stay visible. The bar measures each label against the width left after horizontal system insets. When every name fits an equal slot, the bar keeps one row. When a name would clip, items keep their full label width and wrap onto another row. The rail stays 80 dp when the names fit, and grows when a larger font needs more room. The custom rail scrolls vertically, and each item keeps its full size. A single-pane browser hides the custom rail, the same way it hides the bar. Labels stay on one line, so a name is never broken mid-word. Services grid tiles use a 136 dp minimum width, and names wrap to two lines so a typical name stays readable. List and Clear recents sit on one toolbar row and wrap only when they do not fit. Two panes stay at 800 dp wide and 480 dp tall, and not tabletop. The list and detail panes clip to their bounds. A 1280x800 tablet capture, including the capture attached to the review, does not contain a second copy of "Select a service" at the top edge. `DisplayLayoutTest` renders `MainActivity` with Robolectric native graphics and checks the lock screen, sample dashboard, and Services grid on phone, narrow phone, unfolded, and tablet sizes, including font scales up to 2.0. Screenshots stay in `app/build/display-screenshots`, or in the directory named by `labdeck.displayScreenshots` or `LABDECK_DISPLAY_SCREENSHOTS`.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Phone checks still open: biometric unlock, screenshot blocking when the setting is on or a secret is visible, a real /24 scan, and an export opened on a second device. Known limits: import restores devices and custom CA certificates. An empty device or CA list, including an intentional empty list in a current export, leaves the current devices and CAs in place. A pin from a 61d4ece export stores only the old CA id. That id is remapped when the export also includes the CA id. A 61d4ece file does not include CA ids, so those pins import without a CA link and need a new approval if they depended on a custom CA. That keeps older exports from wiping them. Devices whose host fails LanGate are skipped, and the import summary names each host and the LanGate reason. If every device is rejected, the current devices stay. The blocked log stores a count on each row. A separate first-seen column is not stored. The HTTP headers tool connects only to the addresses LanGate already approved.

## Outage diagnostics

Diagnose is a read-only pass over one saved service. It uses LanGate, the same TCP and HTTP checks as the dashboard, the TLS probe, and the existing ping helper. It does not write or renew certificate pins. Sample mode returns before any lookup and shows labeled simulated steps. Away is decided with the same home probe as the dashboard, including before the first check cycle. A LanGate refusal is written to the blocked-request log. A REACH check reports the port that actually answered. Ping failure is inconclusive: if the port answers, ICMP is treated as likely blocked, and a silent ping plus a silent port is not reported as proof the server is offline. Conclusions are worded as likely causes.

A service can optionally depend on another saved service or device. The picker hides a parent that would close a loop, and save drops that link. Deleting a service or a device clears links that pointed at it. Sample Diagnose buttons open labeled simulated diagnostics and do not touch the network. When two or more services go down in the same check cycle, HomeLab Deck posts one notification with its own tag. A later group does not replace an earlier unresolved group. If one member recovers, is muted, or is deleted, the group is rewritten silently, or the last remaining service gets its individual alert back. An away cycle, or a denied local-network permission, sets status to Unknown but leaves the alert open, so the group stays. A first failed check, a Slow result, and Unknown without an open alert do not keep a service in the group. Flapping alerts stay separate. Import reconciles grouped notifications against the replaced service list. The dashboard lists services that are down now and does not claim they went down together. Quiet hours, mute, recovery notices, the two-failure rule, and the away rule stay as they were. Schema 10 adds `dependsOnServiceId` and `dependsOnDeviceId`. Export and import keep those fields and drop a dangling id.

## Service discovery

Find services is optional and user-started. First-run still offers manual setup and Skip. The scan uses the /24 helper, 32 probes, a 90 second stop, and the ports in `assets/tools-defaults.json`: discovery ports, the web and service ports from the common list, and the default ports of Proxmox, Home Assistant, AdGuard Home, Pi-hole, Uptime Kuma, Nginx Proxy Manager, Jellyfin, and Plex. SSH can mark a host live and is not added as a service. Each address goes through LanGate. HTTP pages may be read without credentials to recognize a product. HTTPS pages are not fetched during discovery, and a certificate is not trusted or saved. The review list marks a host and port that is already saved. Nothing is written until the user confirms. Add stays disabled while a save is in progress, a second tap is ignored, and a repeated confirm re-checks the current saved list so the same host and port is not written twice. An IPv6 scan-from address is refused with a message that /24 scanning needs IPv4. Progress text is updated on the main thread.

After Proxmox, Uptime Kuma, or Nginx Proxy Manager is connected, Devices can import what that API already lists. The saved login is sent only to the origin it was stored for. Proxmox guests are imported only when the API reports a LAN address. IPv6 guest and forward addresses are written with brackets. If a URL still cannot be built, that row is shown without an address and the rest of the import continues. Uptime Kuma monitors are imported only when the status page includes a LAN URL. Duplicate URLs in one result are kept once. Nginx Proxy Manager uses a LAN name or the listed forward address. A missing address is shown and not invented. First-run discovery compares against the services already saved. Sample mode returns labeled examples before any lookup and does not write. The database schema is unchanged.

## Security checkup

Security checkup is a user-initiated, read-only review of saved services. Open it from Dashboard, Tools, or Settings. It does not scan the LAN, does not try exploits, and does not change pins, settings, or services. Live checks go through LanGate. The TLS probe and the pinned client are the same ones Diagnose and the browser already use. Pins are not renewed. Cookie, Authorization, and other credential headers are dropped; only whether HSTS, Content-Security-Policy, X-Content-Type-Options, and clickjacking protection are present is kept.

Unencrypted HTTP, an unapproved certificate, an expired certificate, a changed certificate, and a certificate that is not valid yet are findings. A certificate that expires within 14 days is a warning. Missing security headers are recommendations, not critical findings. Live certificate trust uses TrustEvaluator without writing or renewing a pin, so LOCAL_CA and SYSTEM renewals follow the same decision as the browser. Saved expiry uses `observedNotAfter`, and falls back to `notAfter` only for a leaf pin. Header checks run only for HTTP services. Same-origin redirects are followed through the pinned client; a redirect to another host is not followed, and error responses are not judged as missing headers. A service marked needs attention is not contacted. A service that could not be checked is listed separately from a service that passed. Sample mode returns labeled simulated results keyed by sample service, before any lookup, and does not write. The database schema is unchanged.

## Display mode

Display mode is a full-screen status board for a tablet or phone left on a desk or wall. Open it from Dashboard, Tools, or Settings. It shows a large health banner, the clock, the last check, an outage summary, and a grid of services with status words, names, and latency. Exit display is at the top. Sample mode shows a labeled sample display and does not check or write.

Keep-awake uses `FLAG_KEEP_SCREEN_ON`. It does not add a wake-lock permission. The default keeps the screen on only while the device is plugged in. Settings can keep it awake on battery too, or follow the normal timeout. Leaving display mode, locking the app, or sending the app to the background releases the flag. App lock still covers the display. Auto-refresh uses the existing check engine and pauses when display mode is closed, the app is locked or in the background, sample mode is on, the interval is off, the phone is away, or local-network permission is missing without a VPN. Night-friendly display forces the dark palette. Pixel shift moves the board a few pixels each minute. Display preferences are stored in DataStore and included in encrypted export and import. Two panes stay at 800 dp wide and 480 dp tall, and not tabletop.
