# Build log

## 2026-11-30 — Phase 1: Skeleton

### What was built

- Gradle Kotlin DSL project with a version catalog and the Gradle wrapper, including `gradle-wrapper.jar`.
- An empty Compose app, package `dev.heems.labdeck`, with the design-brief theme: dark by default, a light scheme, and optional Material You that cannot recolor status or error.
- `NavigationSuiteScaffold` for Dashboard, Devices, Tools, and Settings. Each screen is an empty state. Narrow, short, and tabletop windows get a bottom bar. Other windows get a rail.
- `AppContainer`, created from `LabDeckApplication` and provided to Compose.
- Manifest hard rules: `allowBackup="false"`, data-extraction rules that exclude every domain, a network security config that permits cleartext and trusts only system CAs, WebView Safe Browsing off and metrics opted out, the original four permissions, and `ACCESS_LOCAL_NETWORK`.
- `docs/DESIGN.md` and `docs/research/feasibility.md`.
- Example `app/src/main/assets/template.json` using `example.lab` and `192.168.1.x`.
- CI (`lint`, unit tests, and `assembleDebug` on every push and pull request) and a tag workflow that signs `assembleRelease` from the keystore secrets and publishes `labdeck-<version>.apk`.
- Dependabot for Gradle and GitHub Actions.
- MIT license, copyright heems.sec. README, NOTES, and SETUP stubs.

### Decisions

- compileSdk is 37.2. The installed platform's `source.properties` says `AndroidVersion.ApiLevel=37.2`, `PreviewSdkInt=0`, and an empty beta version, so it is a stable minor platform. `sdkmanager --list` also offers 37.0 and 37.1, with 37.2 betas listed separately. targetSdk is 37 because a minor level cannot be targeted. minSdk is 31. Official Android 17 behavior changes say local-network protection is mandatory for target 37 or higher.
- Android Gradle Plugin 9.5.3 with built-in Kotlin. Kotlin 2.4.21 comes from the Compose compiler plugin. Gradle wrapper is 9.9.3. Compose BOM is 2026.11.01. JDK language level is 17, matching CI.
- Material You defaults to off. Theme mode defaults to Dark, with Light and System available. None of that is stored. DataStore is a later phase.
- Visual tokens follow `docs/DESIGN.md`: Fidelity colors from `#6D5CDE`, Manrope plus IBM Plex Mono, the spacing scale, and hairline 20dp settings cards. `NavigationSuiteScaffold` replaces an always-on bottom bar. That is a deliberate spec deviation, checked against the adaptive-navigation guide. Fleet strip and first-run stay out of this phase.
- `ACCESS_LOCAL_NETWORK` is declared and not requested. Onboarding must request it. Denial is UNKNOWN, not DOWN. The platform docs exclude VPN and cellular from the permission; the checks engine will have to honor that later.
- Cleartext is allowed by the network security config. Phase 1 opens no sockets. LanGate, which will restrict destinations, is Phase 2. Trust anchors are system certificates only.
- Release signing config is created only when the keystore file exists and all four signing values are non-blank. Missing secrets do not fail debug or unsigned release builds.
- R8 is off. There is nothing to shrink yet.
- Destinations are a saveable enum. The suite is Material 3 adaptive navigation, not a second navigation graph.
- Navigation icons are bundled Material Symbols (dashboard, devices, handyman, settings), outlined unless selected. `androidx.core`'s signature `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is removed at merge time.
- `MainActivity` handles rotation, split-screen, and resize `configChanges` so the activity is not recreated.
- `template.json` is shipped and not parsed yet.
- Packages for data, net, checks, integrations, security, and widget are not created yet. Empty directories are not stored in git. They arrive with the phases that fill them.
- CI installs the SDK with the repo script because lint needs platform 37.2. The job also runs `assembleDebug` so a broken manifest fails the same way a local check does.

### Problems hit

- `mipmap-anydpi` drops adaptive icons. They stay in `mipmap-anydpi-v26`, and `app/lint.xml` ignores `ObsoleteSdkInt` for that folder only.
- `ListItem`'s `headlineContent` overload is deprecated. Settings uses the trailing `content` lambda.
- `currentWindowAdaptiveInfo` and the old width and height size-class enums are deprecated. The suite type uses `currentWindowAdaptiveInfoV2` and `isWidthAtLeastBreakpoint` / `isHeightAtLeastBreakpoint`.
- `navigationSuiteItems` is not a composable lambda, so `stringResource` has to live inside `label`.
- `stripDebugDebugSymbols` cannot strip `libandroidx.graphics.path.so` and packages it as-is.
- `sdkmanager` in command-line tools 15859902 prints a deprecation warning and still installs packages.

### Verification

On JDK 17, `./gradlew assembleDebug lint testDebugUnitTest` finished BUILD SUCCESSFUL. Lint reported 0 issues. Unit tests: `DestinationTest` and `StatusColorTest`, 2 tests, 0 failures. `assembleRelease` with no signing secrets produced an unsigned APK. The merged debug manifest lists only the five permissions above.

### Launcher icon

The launcher is the rack 1 adaptive icon: an open-frame rack on a sky gradient, with a white monochrome glyph for themed icons. `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` reference those three layers. Preview PNGs were not added.

## 2026-11-30 — Phase 2: LanGate and dashboard

### What was built

- `LanGate` in front of OkHttp. Allow RFC1918, ULA `fc00::/7`, the default suffixes `lab`, `home.arpa`, and `internal`, and up to four confirmed VPN CIDRs. Block fe80::/10, 169.254/16, loopback, CGNAT unless a VPN CIDR covers it, and every public answer.
- Data-driven tests from `app/src/test/resources/langate-vectors.json` v2: 235 gate vectors, 56 config vectors, 19 editor-normalisation vectors (310 tests).
- Room (`labdeck.db`) for services, devices, check results, a simple cert-pin row, and blocked requests. DataStore persists theme, Material You, onboarding, the probe, VPN CIDRs, and suffixes.
- HTTP, TCP, and reach checks, a 30-second dashboard loop, pull-to-refresh, and UNKNOWN when the phone is away or local-network permission is denied.
- Dashboard v1: health header, fleet strip, collapsible groups, service cards. Sparkline and certificate age are placeholders.
- Onboarding asks for `ACCESS_LOCAL_NETWORK` on API 37+, then a probe, then an optional first service.
- 49 selfh.st icons bundled locally, with attribution in About. The Windows logo is the Material glyph instead.
- `versionName` is `0.2.0`.

### Decisions

- fe80::/10 is `BLOCKED_LINK_LOCAL_V6`. A VPN CIDR cannot re-allow it. This replaces the brief's allow-fe80 rule.
- Public VPN CIDRs need an explicit confirm in Settings. Until then they are not applied.
- Suffixes match subdomains only. No public-suffix list is bundled. Broad and wildcard-DNS suffixes are warnings, and resolve-then-check still blocks public answers.
- The service editor shows an `https://` prefix. It does not silently use `http://`. LanGate still rejects a schemeless URL.
- `CertPin` stays `host`, `sha256`, `approvedAt`, `notAfter`.
- `Service.failureStreak` is extra state for the two-failure rule.
- WebView preflight blocks dual-stack names whose AAAA is global or link-local. A confirmed ISP v6 prefix covers the global case. WebSockets wait for a possible later relay. This phase does not add a WebView.
- Phase 1 review: restored the AndroidX signature permission, run lint and unit tests in the release workflow and fail on a version/tag mismatch, lock the light surface tint, fix the Material You hint, map every type role to Manrope, extend About attribution, apply the saved theme before the first frame, checksum the SDK zip, and pin Actions by SHA. `ProfileInstallReceiver` guarded by `DUMP` stays. The Pulse-L end cap stays.

### Verification

JDK 17, `./gradlew assembleDebug lint testDebugUnitTest`: BUILD SUCCESSFUL. Unit tests: 319, 0 failures (`LanGateVectorTest` 310, `StatusRulesTest` 5, `HttpChecksTest` 2, `DestinationTest` 1, `StatusColorTest` 1). Lint: 0 errors. The merged debug manifest has the five app permissions plus `dev.heems.labdeck.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature). `ProfileInstallReceiver` is exported with `DUMP`. `stripDebugDebugSymbols` still packages `libandroidx.graphics.path.so` and now also `libdatastore_shared_counter.so`.

### Review fixes and Graphite

- Allowed IP literals now return `connectIps`, so `LanGate.decide` and `LanDns` can connect to `192.168.1.1`, ULA, and unwrapped IPv4-mapped addresses. Tests cover `decide` and `LanDns`, not only `GateEval`.
- The vector file is locked at version 2 and 310 cases. The TTL rebinding sequence runs on one `LanGate` with a resolver that changes between steps.
- `http://192.168.1.1` can be saved and checked. Only `example.lab` skips live checks.
- TCP, REACH, the home probe, and `LanDns` write blocked requests.
- A VPN still runs checks when local-network permission is denied. The probe uses the configured port or scheme, and otherwise the reach policy.
- The gate is seeded from the saved settings before the first check.
- `kotlinx-coroutines-android` is 1.11.0.
- Colors are the Graphite palette. `surfaceTint` is transparent. Up is the palette teal (`#8FD3C1` / `#0F6E5A`), not a separate green. Slow is warning, Down is error, Unknown is `onSurfaceVariant`, and info is secondary. Contrast ratios are in `docs/DESIGN.md` §4. The Pulse-L mark is `#A99BFA` on a graphite background. Layout, type, and shapes are unchanged.
- LanGate vectors are v2.1 (`vectorCount` and the section counts live in the file). Every ALLOW asserts `connectIps` through `LanGate.decide` and `LanDns`.

## 2026-11-30 — Phase 3: browser and certificate pins

### What was built

- One trust decision for OkHttp and the WebView: exact SHA-256 leaf pin, same-key renewal, or an imported CA checked with `CertPathValidator`.
- A browser with a slim bar, a trust sheet, a certificate-changed pane (Approve / Reject), and a blocked-link pane (Copy link, then confirm before the system browser).
- Per-service WebView profile when `MULTI_PROFILE` is supported. No `addJavascriptInterface`. File and content access stay off.
- The loopback WebSocket relay is a disabled stub. Tools shows that it stays off until the on-device P-3 test passes.
- The dashboard summary card uses the full width.

### Decisions

- A renewed certificate with the same public key is accepted and the pin is updated. The dashboard banner says it happened. The setting defaults to on.
- A changed key always blocks and shows the old and new fingerprints.
- `handler.proceed()` is called only after that trust decision.
- Cleartext is still allowed by the network security config because it cannot name CIDRs. LanGate is what refuses a host that is not allowlisted, including cleartext.
- Android 17 turns Certificate Transparency and ECH on for the platform stack. A leaf pin and an imported CA use our own trust manager, so a self-signed LAN certificate is not rejected for missing public CT logs. The system verifier still applies CT to publicly trusted chains. ECH is not used for an IP address or a name with no public HTTPS record, which is the usual LAN case. The probe sets SNI only for names.

### Verification

JDK 17, `./gradlew assembleDebug lint testDebugUnitTest`: BUILD SUCCESSFUL. 335 unit tests, 0 failures. Lint: 0 errors.

## 2026-12-05 — Phase 3 review blockers, then Phase 4

### Network security config

- Left Certificate Transparency at the platform default. The file does not set `certificateTransparency` and does not add an app-wide trust anchor.
- `base-config` now contains `<domainEncryption mode="disabled"/>` so API 37 does not send ECH GREASE. OkHttp ECH, `AndroidDns`, and `DnsOverHttps` stay off. `LanDns` is the only resolver.
- Phase 6 note: the Sunshine confirm-up default port is 47989, and the user can edit it.

### Phase 3 review

- **B1 fixed.** `LanGate.checkSyntax` does not resolve. WebView `shouldOverrideUrlLoading` and `onReceivedSslError` use it. Opening a page calls `decide` on `Dispatchers.IO`. `shouldInterceptRequest` still resolves.
- **B2 fixed.** `trusted_ca.sha256` is a unique index on the entity. Schema export is on and `app/schemas` is committed. Robolectric opens a Phase 1 database and a Phase 2 database and migrates both to version 3.
- **B3 fixed.** `PinnedClientFactory` installs `PinningTrustManager`, a hostname verifier, and `BoundHostInterceptor`, with redirects off. An HTTPS health check with no pin uses `CertProbe` and does not call the platform client. A pinned host uses the pinned client.
- **B4 fixed.** WebView intercept and the open preflight use `EvalMode.WEBVIEW_PREFLIGHT`. A mixed private and public answer is blocked.
- **B5 fixed.** Same-key renewal sets `renewalNotice` with host and port, the dashboard reads it, and a silent low-importance notification is posted. The same text is not posted twice.
- **S1 fixed.** A subresource trust problem does not replace the page. Approve and re-pin use the host key from the error URL.
- **S2 fixed.** The trust sheet offers the suggested modes, shows subject, issuer, dates, SANs, and fingerprint, and the expired checkbox gates the button. Re-pin probes again.
- **S3 fixed.** The pin snapshot is updated before `approve`, `renew`, `repin`, and `remove` return. `remove` reads the old fingerprint first.
- **S4 fixed.** System trust checks the hostname with `OkHostnameVerifier` after `checkServerTrusted`, and the auth type follows the leaf key. The trust manager factory is built once.
- **S5 fixed.** `onPageCommitVisible` stops a main-frame load when a leaf pin matches neither the certificate nor the key. Subresources stay unchecked there.
- **S6 fixed.** WebView blocks call `recordBlocked` with source `webview`.
- **S7 fixed.** Room 3 stores blocked rows as host, port, reason code, and source. The row has no URL, path, or query. A unit test feeds `https://x.lab:8123/api?access_token=SECRET#frag` and the stored fields do not contain the token, `?`, or `/api`.
- **S8 fixed.** A `ServiceWorkerClient` gates worker fetches with the WebView preflight.
- **S9 fixed.** The system browser is offered only for `http` and `https`, with `CATEGORY_BROWSABLE` and `runCatching`. The pane shows the real reason code.
- **S10 deferred.** There is no retained WebView to call `clearSslPreferences` on after a re-pin, and the certificate list is not a settings section yet.
- **S11 fixed.** IP literals, including IPv6, do not get an SNI name. Hostname checks use `OkHostnameVerifier`.

### Check history

- `HistoryModel` matches the 60 vectors in `phase4-vectors.json`: raw samples for 7 days, hourly for 90 local days, daily for 400 local days, flap after 3 outages in 60 minutes, silent quiet hours, and same-day cert escalation only when the level rises.
- `certNotAfter` is no longer a column on `check_results`. Migration 3 to 4 copies the other columns and drops it. The certificate end date stays on the pin. `SchemaMigrationTest.phase3DatabaseDropsCertNotAfter` checks a version 3 database, and the Phase 1 and Phase 2 upgrades also assert the column is gone.
- Charts are Compose `Canvas` sparklines and uptime bars. Up is teal. There is no chart library. Tapping a sparkline on a dashboard card or a Services tile opens history. Long-press History does the same.
- `StatusWorker` is a 15-minute `PeriodicWorkRequest` that requires a network connection. It does not call `setForeground` or `retry()`. Each check advances the alert model and `postHomelabAlerts` posts it.
- Channels are `status_down` (high), `status_recovered` (default, 6 hour timeout), and `cert_expiry` (default), in the Homelab group. Quiet hours set `setSilent` and no vibration, and the alert is still posted. Three outages in 60 minutes become one ongoing flapping alert on the same tag. Two or more alerts in a cycle use one summary. Settings explains why notifications are needed and offers Allow, then Open settings if the permission is denied.
- `AlertPostingTest.vectorsDriveChannelsSilenceFlapAndRecoveryTimeout` reads the phase 4 vectors. `HomelabNotifierTest.postsSilentRecoveryWithSixHourTimeout` checks the posted notification.

### Services launcher

- Services is its own destination in `NavigationSuiteScaffold`, between Dashboard and Devices.
- The page lists every configured service with the bundled icon or a monogram, the name, the host, and a status dot from the latest check.
- Favorites stay on top and can move up. Other groups sort A–Z, and names sort A–Z inside a group.
- Search filters name, host, and group. Enter opens the service when one row matches.
- A tap opens the in-app browser after `LanGate` runs on a background thread. Long-press copies the URL, edits, pins a favorite, or opens the system browser after a confirm, and only for `http` or `https`.
- The grid is 3 columns under 400dp, 4 under 600dp, and at least 6 when wider. List or grid is stored in DataStore.
- The empty state links to Add service. Example hosts in tests are `example.lab` and `192.168.1.x`.
- A static shortcut named Services opens `labdeck://services`. The widget and Quick Settings tile stay for Phase 5.

### Verification

JDK 21 locally (CI still uses 17). `./gradlew assembleDebug lint testDebugUnitTest`: BUILD SUCCESSFUL. 354 unit tests, 0 failures. Lint completed with no errors, including `<domainEncryption mode="disabled"/>` on compileSdk 37.2.

### Tests that cover the Phase 3 review

- **B1 fixed.** `WebViewGateTest.syntaxCheckNeverResolves`, `WebViewGateTest.hostnameOpenResolvesOffTheCallingThread`.
- **B2 fixed.** `SchemaMigrationTest.phase1DatabaseGainsTheTrustedCaIndex`, `SchemaMigrationTest.phase2DatabaseDedupsTrustedCasAndAddsBlockedPort`.
- **B3 fixed.** `HealthPinningTest.unapprovedHttpsDoesNotUsePlatformTrust`, `HealthPinningTest.approvedHttpsUsesThePinnedClient`, `HealthPinningTest.redirectGuardNeverReachesAForeignHost`.
- **B4 fixed.** `WebViewGateTest.webViewPreflightRejectsMixedAnswers`.
- **B5 fixed.** `HomelabNotifierTest.sameKeyRenewalPostsASilentNoticeWithThePort`. The dashboard reads `renewalNotice` in `DashboardScreen`.
- **S1 fixed.** A subresource uses `BrowserPhase.Review` and the error host key. There is no separate unit test; the browser client carries the `HostKey`.
- **S2 fixed.** The trust sheet takes the suggested mode and the expired checkbox. There is no separate unit test.
- **S3 fixed.** `PinRepository` updates the snapshot before returning. There is no separate unit test.
- **S4 fixed.** `AndroidSystemTrust` checks the hostname after the platform trust manager. There is no separate unit test.
- **S5 fixed.** `BrowserClient.onPageCommitVisible` stops a mismatched leaf pin. There is no separate unit test.
- **S6 fixed.** WebView blocks call `recordBlocked` with source `webview`. Covered together with S7 by `WebViewGateTest.blockedLogDropsTheUrl`.
- **S7 fixed.** `WebViewGateTest.blockedLogDropsTheUrl`.
- **S8 fixed.** `LanGateServiceWorkerClient` uses the WebView preflight. There is no separate unit test.
- **S9 fixed.** `BlockedLinkPane` offers the system browser only for http and https. There is no separate unit test.
- **S10 deferred.** No retained WebView receives `clearSslPreferences` after a re-pin, and Settings does not list certificates yet.
- **S11 fixed.** `CertProbe` skips SNI for `literalAddress`, and hostname checks use `OkHostnameVerifier`. There is no separate unit test.

## 2026-12-07 — History views and favicon safety

### What changed

- History reads the tiers. The screen has 24 hours (raw), 90 days (hourly), and 12 months (daily, kept 400 days), with uptime for the selected window. Dashboard sparklines read `check_sample`. `check_results` remains the latest-status table.
- `HistoryStore.maintain` runs at most once an hour, deletes by cutoff instead of `NOT IN`, and keeps 3 days of raw samples when the database file is over 64 MB. Database errors return false and do not fail `checkAll`. `HistoryStoreTest` covers roll-up, the 7-day prune, the open hour, the 400-day cut, a second run that changes nothing, and the 64 MB guard.
- Favicon fetch runs on `Dispatchers.IO`, stops at 256 KB using Content-Length and a bounded read, checks dimensions before decode, and parses ICO directory entries. Failures keep their message. A WebView icon is saved only when the page is that service and LanGate allows the host.
- Favorites store `favoriteRank`. Opening a service writes `lastOpenedAt`. Clear recents clears it. Search uses the tags field. Deleting a service deletes its icon files, and a host change drops the cached favicon.
- A status notification's tap opens that service's history. Equal quiet-hours bounds are off. `USE_BIOMETRIC` is removed until Phase 7. `catch (Exception)` rethrows cancellation. The pinned-client cache drops the oldest host past 32.

### Deferred

- S4, a real TLS handshake test, and S7, `clearSslPreferences` plus a Certificates screen, stay for Phase 5. Two panes at 800×480 dp stay there too.

## 2026-12-08 — Phase 5: panes, widget, tile, shortcuts

### What was built

- Two panes at width ≥ 800 dp and height ≥ 480 dp, not tabletop, from `LocalWindowInfo`. `PaneDirectiveTest`.
- A Glance home-screen widget with a config activity that stores up to four service ids. No network in the snapshot builder.
- One Quick Settings tile that opens the app. Wake and AdGuard do not send packets.
- Static shortcuts target `ShortcutEntryActivity` (`Theme.NoDisplay`, not exported, empty task affinity). `ShortcutEntryTest` covers a bad id, history redelivery, the 120 second hold, and `CLEAR_TOP` without `CLEAR_TASK`.
- Editor and settings validation for URLs, ports, tags, quiet hours, and the probe host. `FieldRulesTest`.
- A real TLS handshake in `PinnedHandshakeTest`. Certificates can be listed and removed, which calls `clearSslPreferences`.
- Erase all data requires the typed word ERASE. `LocalDataEraseTest`. The support mail action was removed in the family-copy pass.
- The merged release manifest has no foreground-service permission and no `SystemForegroundService`. `versionCode` is still 2.

### What Nick should see

On a phone-width window, one pane and a bottom bar. At 800 by 480 or larger, Dashboard and Services keep the list beside the open service. The widget can be placed from the launcher. Quick Settings shows Open LabDeck. Wake a device and Pause ad blocker appear after they are saved in Settings. Long-press the launcher icon for Recheck all, Services, and favorite services. Settings → Erase all data returns to the first-run screen after ERASE is typed. Support starts an email.

## 2026-12-09 — Phase 5 review fixes

### What changed

- Browser sessions keep one WebView per service across a pane change. Erase, delete, and pin removal clear SSL preferences on those views and on `svc-*` profiles.
- The widget follows live status, including Away, pushes after checks, opens through the trampoline, and uses day/night status colors. The config activity returns `RESULT_OK` with the widget id. A 110 dp height shows no rows.
- Shortcuts sync at process start and after save, delete, and reorder. `MainActivity` ignores shortcut, tile, and widget extras unless `ShortcutEntryActivity` issued the token. `PendingEntryStore` is locked, and a launch without that token calls `drop()`.
- Wake a device and Pause ad blocker are disabled until configured. Wake is a LanGate-checked UDP magic packet. Pause is AdGuard's protection API through the pinned client, with the secret in Tink and Keystore.
- Erase also cancels notifications and shortcuts, and clears secrets through the secret box and Keystore rather than by file name.
- CI `push` is limited to `main`. The Robolectric SDK 34 jar name is read from the catalog's Robolectric artifact. A replaced pinned client closes the previous pool. The 64 MB guard test covers the over-limit path. `PaneDirectiveTest` runs all 12 pane vectors.

### Verification

`./gradlew testDebugUnitTest lintDebug processReleaseMainManifest`, then `.github/scripts/check-no-foreground-service.sh`. 396 tests, 0 failures. Lint 0 errors. No new `uses-permission`. `versionCode` is still 2.

## 2026-12-27 — Phase 8: polish and release prep

Sample data for review, TalkBack labels on service actions, the 1.0.0 version scheme, a release workflow that signs only after the `release` environment is approved, and `docs/PLAY.md` for the key steps Nick runs himself. Phase 6 fixture gaps, the gated-client alias check, and the DNS-rebinding error text are fixed. No key was created, and nothing was tagged or published.

Build: `./gradlew assembleDebug lint testDebugUnitTest processReleaseMainManifest`.

## 2026-12-27 — Phase 8 after the Phase 7 review fixes

Phase 7 at `61d4ece` was merged into this branch. CI is pinned, the release stays a draft, service cards read as one TalkBack sentence, and SETUP records the Obtainium filter. Nick still creates the signing keys and publishes a release himself.

## 2026-12-27 — Phase 8 review follow-ups

Importing a file with secrets asks for authentication whenever the device can use a biometric or the device credential. Skipped devices are named with the LanGate reason. A service that fails the LAN check keeps its name and stores `needsAttention` separately, including a migration from the old name suffix. Pins remap a legacy CA id when the export includes that id. Crash reports keep scrubbed thread stacks. Release builds minify and shrink. The hinge Compose test runs on the debug unit-test variant, because the release unit-test manifest does not declare `ComponentActivity`.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 471 debug tests and 468 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints.

## 2026-12-27 — Phase 8 release and sample-data fixes

The signing job installs pinned build-tools 36.0.0 without checking out the repository, verifies the APK signature, and writes a Verify this release section with the package name and certificate SHA-256. A dry-run workflow checks that tooling without secrets or a tag. Sample mode shows the placeholder catalog everywhere and does not contact the network. The public site drafts are in `docs-site/`, Play drafts are in `docs/play/`, and Pages stays manual-only.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 474 debug tests and 471 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints.

## 2026-12-27 — Pre-release gaps

The tag release build reads `LABDECK_SENTRY_DSN` from the `release` environment and fails if it is missing. Pull request CI does not receive that secret. Crash reporting stays off by default. The same workflow builds `bundleRelease`, signs the AAB with the upload key, verifies it, and stores the signed bundle as the `play-aab` workflow artifact. The GitHub draft release still gets only the APK and its checksum. Sample widget and shortcut ids do not open the browser or start a network check. Sample dashboard sparklines do not open History.

Build: `./gradlew assembleDebug assembleRelease bundleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 474 debug tests and 471 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints. Unsigned `homelabdeck-release.aab` was produced. A throwaway `jarsigner` sign and verify of that bundle reported `jar verified.`

## 2026-12-27 — Release signing verification

apksigner 36.0.0 signs the minSdk 31 release APK with v1 false, v2 false, and v3 true. Verification now accepts v2 or v3 and still rejects unsigned, tampered, wrong-key, and v1-only APKs. Play bundle verification requires exactly one upload-key signer, no unsigned entries, and a certificate different from the APK signer. `LABDECK_SENTRY_DSN` moved to a `release-build` environment with no required reviewer, so a tag still needs one approval on `release`. Unsigned APK and AAB artifacts are kept for 1 day.

Build: `./gradlew assembleDebug assembleRelease bundleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest` and `.github/scripts/test-release-signing.sh`.

Local verification: 474 debug tests and 471 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints. Throwaway-key signing checks: 12 passed, including a v3-only APK success and rejections for unsigned, tampered, wrong-key, v1-only, unsigned AAB entries, and an AAB signed with the app-signing key.

## 2026-12-27 — Lock screen and dashboard display fixes

The lock screen title and body used Compose's default black content color, so they disappeared on the dark background. `LabDeckTheme` now wraps content in a `Surface` with the background and on-background colors, and the lock screen adds safe-drawing padding. The dashboard header no longer repeats Away, and status chips summarize each status with a count. Service cards top-align the icon, keep the full name, and fill the list pane. The phone Dashboard label stays on one line, including at a larger font scale. The sample banner and the list sit in one column, so the tagline is not covered. App lock still hides the rest of the UI, and `FLAG_SECURE` stays on.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 490 debug tests and 487 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints. Robolectric native-graphics screenshots of the lock screen and sample dashboard were checked at phone, unfolded, and tablet sizes in dark and light themes, plus the phone dashboard at font scale 1.3.

## 2026-12-27 — Phase 7: tools and security

Tools vet a target through LanGate and connect only to the addresses it already approved. The blocked-request log stores host, port, reason, and source, keeps 5,000 rows or 30 days, and can be cleared. App lock uses a strong biometric or the device credential, starts locked, and locks again after five minutes in the background. Screenshots are blocked by default. Export containers use Argon2id and AES-256-GCM. Crash reports use the Sentry Android SDK, stay off by default, and a debug build has no DSN. Nick approved the crash-reporting defaults on 2026-12-12. The approved wording is in `SPEC.md`.

Build: `./gradlew assembleDebug lint testDebugUnitTest processReleaseMainManifest`.

Local verification: 455 tests, 0 failures. Lint 0 errors, 38 warnings, 2 hints.

Phone checks: unlock with a fingerprint or PIN, confirm a screenshot is blocked, run a port check against a LAN host, and export then import on a second device.

Known limits: import restores services, pins, devices, and custom CA files. A separate first-seen column is not stored on blocked rows.

## 2026-12-27 — Phase 7 review fixes

The About footer is again "No ads. No tracking. Your data stays on this device." Crash `beforeSend` sends the allow-listed event. Widget setup and the Wake and Pause tiles stay behind the app lock. Screen-off locks the app. Export asks for the passphrase twice, reads the file back, and asks for authentication before tokens. Import is a transaction, validates suffixes, and can skip pins. Tools keep the last 10 targets, check the local-network permission, query DNS types, scan in parallel with a 90 second stop, and confirm Wake. The blocked log coalesces, caps floods, and can be filtered.

Build: `./gradlew assembleDebug lint testDebugUnitTest processReleaseMainManifest`.

Local verification: 457 tests, 0 failures. Lint 0 errors, 41 warnings, 2 hints.

## 2026-12-27 — Phase 7 re-review fixes

The shared lock now reads the setting live and applies the background timeout itself, so widget setup and the Wake and Pause tiles stay locked. Sentry events are rebuilt from the allow-list. Settings keeps FLAG_SECURE while the passphrase fields are on screen. Import checks custom CAs, remaps pin CA ids, and leaves devices and CAs alone when an older file has empty lists. Importing secrets asks for authentication when the app lock is on. Blocked HTTP hosts are stored without the URL. Erase clears recent tool targets. Imported secrets must match a bound origin, and old integration secrets are replaced. LAN suffix warnings appear on the import summary. A service that fails the LAN check is muted. Screen-off receivers are unregistered with the activity. Sentry keeps the OS name and version, and thread names only when they match the allow-list.

Local verification: 464 tests, 0 failures. Lint 0 errors, 43 warnings, 2 hints.

## 2026-12-09 — Phase 6: integrations

Home Assistant, AdGuard Home, Proxmox, Nginx Proxy Manager, Uptime Kuma, and saved Grafana URLs. Each client returns a typed result. Requests go through `GatedWire`. The Devices screen stores tokens in the secret box and masks them. An http service shows Unencrypted in the browser bar. Opening Certificates, history, or the editor in a single pane drops the hidden WebView. CI runs `check-gated-clients.sh`. SPEC rule 8 is recorded as a permissive network security config with enforcement in code.

### What to check on a phone

Open Devices. Save a Home Assistant URL and token, then Wake PC. The request uses the PC's own IP. AdGuard uses the Pause tile login. Proxmox reads without a power token; Start asks you to confirm. NPM shows a host count after login. Kuma shows UP or DOWN. Grafana lists the URLs you saved. An http service bar says Unencrypted.

### Known limits

Home Assistant must already have the wake_on_lan action. The wake watch stops at 90 seconds. NPM two-factor login is not handled. Proxmox power is start, shutdown, or reboot for the guests last read. Grafana does not call an API.

## 2026-12-09 — Family copy

The dashboard header uses `Brand.TAGLINE`, "Your homelab, at a glance." An empty string hides that line and the layout keeps no gap. Settings → About keeps Version, Privacy policy, and Terms. The crash-report toggle waits for Phase 7. Support, the mailto action, and "Source on GitHub" are not in the app. `heems.sec@gmail.com` is only on the privacy and terms pages. The About footer is one line: "No ads. No tracking. Your data stays on this device."

## 2026-12-09 — Delta fixes before merge

Profiles that are still loaded are recorded and deleted on the next cold start, before any WebView. Sessions live in an activity ViewModel and use a context wrapper. Closing the browser, or leaving Dashboard and Services, destroys that WebView so the next open checks the certificate again. A configuration change keeps only the visible session. The Pause tile treats only a 2xx response as paused. Wake sends to the address LanGate already returned. Deleting a service or changing its origin removes the plain-HTTP opt-in. The layout follows the window. LabDeck adapts to any phone or tablet, with extra hinge handling on foldables. Two panes stay at 800 dp by 480 dp. A vertical separating hinge, read from `WindowLayoutInfo`, only moves that split. Until that info arrives the layout stays one pane. Tabletop stays one pane, and the navigation bar uses that same choice. Rotate and resize on any phone or tablet. WindowManager is 1.5.1.

### Verification

`./gradlew assembleDebug lint testDebugUnitTest processReleaseMainManifest`, then `.github/scripts/check-no-foreground-service.sh`.

## 2026-12-27 — Display fixes before release

Navigation labels follow the system font scale. Each label is measured against its slot. If any destination would clip or break, the bar or rail hides the text and the icon keeps the TalkBack name. The lock screen scrolls, so Unlock stays reachable on a short window and at font scale 2.0. Services grid tiles are at least 136 dp wide, and names wrap to two lines. List and Clear recents share one toolbar row. Two panes still start at 800 dp by 480 dp. With no hinge, the list and detail panes split the remaining width evenly. List and detail panes clip to their bounds. The 1280x800 tablet captures do not show a second "Select a service" title at the top edge. Sample mode, the session lock, and `FLAG_SECURE` are unchanged.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 501 debug tests and 498 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints. `DisplayLayoutTest` rendered phone, 320 dp, short, unfolded, and tablet sizes, including font scale 2.0.

## 2026-12-27 — Navigation labels and lock screen centering

Destination names stay visible on 320 dp, 360 dp, and 411 dp phones, and on the tablet rail, including font scales 1.3 and 2.0. The bar uses the width left after horizontal system insets. If a label does not fit an equal slot, the item keeps the full name and the bar wraps to another row. The rail grows past 80 dp when the longest label needs it. Labels use `labelLarge` and follow the system font scale. The lock screen centers its content on windows 600 dp and wider. Sample mode, the session lock, and `FLAG_SECURE` are unchanged.

Build: `./gradlew testDebugUnitTest testReleaseUnitTest lintDebug`.

Local verification: 511 debug tests and 508 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints. `DisplayLayoutTest` checks that each destination label is painted and unclipped at 320 dp, 360 dp, and 411 dp, and on the tablet rail, at font scales 1.0, 1.3, and 2.0.

## 2026-12-27 — Custom rail hide and scroll

The custom rail hides while a single-pane browser is open. It scrolls vertically on a short window, and each destination keeps its full size. Bottom-bar row packing counts the icon pill width. Custom navigation groups are selectable so TalkBack can announce position. Labels stay visible and follow the system font scale. App lock, `FLAG_SECURE`, sample mode, and the two-pane rule are unchanged.

Build: `./gradlew testDebugUnitTest testReleaseUnitTest lintDebug`.

Local verification: 514 debug tests and 511 release tests, 0 failures. Lint 0 errors, 34 warnings, 2 hints.

## 2026-12-28 — Outage diagnostics

Diagnose runs the existing LAN checks for one down or slow service and explains the result as a likely cause, with next steps. Simultaneous downs become one notification. A shared host, a saved Depends on link, or the saved Proxmox host is named only when the app already knows it. Schema 10 stores the optional dependency. Sample mode still does not touch the network. Version stays 1.0.0.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 530 debug tests and 524 release tests, 0 failures. Lint 0 errors, 36 warnings, 3 hints.

## 2026-12-28 — Outage diagnostics review fixes

Grouped down notifications keep a unique tag, survive a later group, and stay until every member has recovered, been muted, or been deleted. Flapping stays separate. Diagnose probes home or away before the first check cycle, records LanGate refusals, reports the REACH port that answered, and does not renew pins. Sample mode shows labeled simulated diagnostics with no network access. Sample Diagnose buttons open that screen. Deleting a device clears Depends on links. The picker hides a parent that would close a loop.

Build: `./gradlew assembleDebug lint testDebugUnitTest testReleaseUnitTest`.

Local verification: 540 debug tests and 534 release tests, 0 failures. Lint 0 errors, 36 warnings, 3 hints.

## 2026-12-28 — Grouped alerts across away cycles

An away check leaves a down alert open and sets status to Unknown. Grouped notifications now keep those members, matching individual down alerts. Returning home does not need a new down transition to keep the outage visible. Import reconciles grouped notifications after the service list is replaced.

Build: `./gradlew assembleDebug lint testDebugUnitTest testReleaseUnitTest`.

Local verification: 543 debug tests and 537 release tests, 0 failures. Lint 0 errors, 36 warnings, 3 hints.

## 2026-12-28 — Security checkup

Security checkup reviews saved services when the user asks. It reports unencrypted HTTP, certificate approval and expiry, changed or not-yet-valid certificates, imported CA expiry, and recommended security headers. Missing headers stay recommendations. Services that could not be checked are separate from services that passed. Sample mode shows a labeled simulated checkup with no network access and no writes. Version stays 1.0.0.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 555 debug tests and 546 release tests, 0 failures. Lint 0 errors, 36 warnings, 3 hints.

## 2026-12-28 — Security checkup review fixes

Live certificate findings now follow TrustEvaluator for leaf, local CA, and system trust, including same-key renewals when automatic acceptance is off. Saved expiry matches CheckEngine. Header checks stay on HTTP services, follow same-origin redirects, and skip error pages. Needs-attention services are not contacted. Sample results stay with each sample service. Progress updates run on the main thread. The dashboard tagline uses a taller line height so wrapped lines do not collide at a large font.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 566 debug tests and 557 release tests, 0 failures. Lint 0 errors, 36 warnings, 3 hints.

## 2026-12-28 — Faster first-run setup

Find services is an optional first-run step and stays available from Dashboard, Tools, and Settings. The existing /24 scan now recognizes common services, fills a name, group, and bundled icon, and lets the user review and add several at once. Connecting Proxmox, Uptime Kuma, or Nginx Proxy Manager can offer an import of services that API already lists. Discovery and import start only when asked, show progress, can be cancelled, and add nothing until confirm. Sample mode shows labeled examples with no network access and no writes. Certificates are not trusted or saved during discovery. Version stays 1.0.0.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 585 debug tests and 573 release tests, 0 failures. Lint 0 errors, 36 warnings, 3 hints.

## 2026-12-28 — Discovery import and add review fixes

IPv6 addresses from Proxmox or Nginx Proxy Manager are bracketed before a service URL is built. A URL that still cannot be built becomes a missing-address row instead of aborting the import. Add is disabled while saving, a second tap is ignored, and confirm re-checks the current saved list, then marks added rows as already saved. Duplicate URLs in one result are kept once. First-run discovery compares against saved services. Progress text updates on the main thread. An IPv6 scan-from address asks for IPv4.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 592 debug tests and 580 release tests, 0 failures. Lint 0 errors, 36 warnings, 3 hints.

## 2026-12-28 — Display mode

Display mode shows a large health banner, clock, last check, outage summary, and service grid for a tablet or phone on a desk or wall. Open it from Dashboard, Tools, or Settings. Keep-awake uses `FLAG_KEEP_SCREEN_ON` and defaults to while plugged in. App lock hides the display and releases keep-awake. Sample mode shows a labeled sample display with no network access and no writes. Version stays 1.0.0.

Build: `./gradlew assembleDebug assembleRelease lint testDebugUnitTest testReleaseUnitTest processReleaseMainManifest`.

Local verification: 613 debug tests and 601 release tests, 0 failures. Lint 0 errors, 37 warnings, 3 hints.

## 2026-12-31 — Activity result request codes

`MainActivity` extends `FragmentActivity` for BiometricPrompt. AndroidX Biometric 1.1.0 pulled in Fragment 1.2.5, whose `checkForValidRequestCode` rejects request codes above 16 bits. Activity 1.13.0 generates codes at or above `0x10000`, so every `rememberLauncherForActivityResult` launch crashed: onboarding local-network and alerts, Settings alerts, backup export, backup import, and the editor image picker. The app now declares Fragment 1.8.9 directly. `ActivityResultLaunchTest` launches those contracts through `activityResultRegistry` and asserts the request code is at least `0x10000` and that the launch reaches the permission request or started activity. Version stays 1.0.0.

Build: `./gradlew testDebugUnitTest testReleaseUnitTest lintDebug`.

Local verification: 619 debug tests and 607 release tests, 0 failures. Lint 0 errors, 38 warnings, 3 hints. `ActivityResultLaunchTest` failed on Fragment 1.2.5 with `Can only use lower 16 bits for requestCode` and passed after the 1.8.9 pin. `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` resolves `androidx.fragment:fragment` to 1.8.9.

## 2026-12-31 — Screenshots allowed by default

Screenshots are allowed unless Block screenshots is on. `FLAG_SECURE` still turns on while an export passphrase, a typed integration token, or a typed password is on screen. People who already turned Block screenshots on keep that choice. App lock still hides the recents thumbnail. Version stays 1.0.0.

Build: `./gradlew testDebugUnitTest testReleaseUnitTest lintDebug`.

Local verification: 625 debug tests and 613 release tests, 0 failures. Lint 0 errors, 38 warnings, 3 hints.
