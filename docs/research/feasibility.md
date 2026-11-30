# LabDeck: Android feasibility check

Prepared 2026-11-30 by LabDeck Helper for the LabDeck App bot. Scope: the questions in its brief, plus other spec items I found while checking. Sources: AOSP/libcore, Chromium `android_webview` + `content` source (current `main`), developer.android.com reference/release pages. All were read on 2026-11-30. Raw source copies used for this check: `/workspace/labdeck/helper/src/`.

Verdict key: ✅ feasible as specced · ⚠️ feasible with changes · ❌ not feasible as written

---

## 0. Most important: local network permission (not in the spec)

**Verdict: ❌ for spec rule 9 as written. Must change before Phase 2.**

- Android 17 (API 37) has been stable since 2026-06-16. For apps that **target SDK 37+**, it **blocks all local-network traffic by default**. The app needs the new **runtime** permission `android.permission.ACCESS_LOCAL_NETWORK` (protection level *dangerous*, in the NEARBY_DEVICES group).
- The block covers outgoing TCP, UDP unicast/broadcast/multicast, OkHttp and Cronet ("implemented deep in the networking stack"). **WebView traffic inherits the host app's permission state.** Exceptions: traffic to the device's own DNS server on port 53, and **VPN/cellular interfaces** (the permission is defined for broadcast-capable interfaces only, i.e. Wi-Fi and Ethernet).
- Apps that target ≤36 get an implicit grant through INTERNET for now. Google Play: as of the 2026-10-29 policy, apps that target 37+ must file a Play Console declaration to use this permission.
- Not stated in the docs: whether ICMP ping sockets count. **Test on a device.**

**Recommendation:** "compileSdk/targetSdk = latest stable" means 37, so:
1. Add `ACCESS_LOCAL_NETWORK` to the allowed permission list in spec §2.9 and the manifest.
2. Request it at first-run onboarding, with a short rationale screen ("LabDeck talks only to your home network…").
3. Handle denial everywhere. Return a typed `LocalNetworkDenied` result, add a dashboard banner with a "Grant" button, and treat it as UNKNOWN, not DOWN.
4. Over VPN the app keeps working even without the grant. That's worth a note in SETUP.md.
5. If the Phase 1 skeleton sets targetSdk 36 instead, nothing breaks today, but the move to 37 becomes a required migration later. Build the permission flow now.

Sources: https://developer.android.com/privacy-and-security/local-network-permission · https://developer.android.com/about/versions/17/behavior-changes-17 · https://developer.android.com/reference/android/Manifest.permission#ACCESS_LOCAL_NETWORK · https://support.google.com/googleplay/android-developer/answer/18100766 · https://android-developers.googleblog.com/2026/06/Android-17.html

---

## 1. `InetAddress.isReachable` without root

**Verdict: ⚠️ It works without root, but it's a poor up/down signal. Keep it only as the REACH check, with a TCP fallback.**

What AOSP actually does (`libcore/ojluni/.../java/net/Inet6AddressImpl.java`, `isReachable`):
1. **ICMP first, with no root needed.** It opens an unprivileged ping socket `socket(AF_INET[6], SOCK_DGRAM, IPPROTO_ICMP[V6])`. It sends one echo per second until the timeout and matches the reply by ICMP id and sequence. This works because Android's `init.rc` sets `net.ipv4.ping_group_range` to `"0 2147483647"`, so every app UID may open ping sockets.
2. **Then a TCP fallback to port 7 (echo).** `connect(addr, 7, timeout)`. If it connects, or the host answers with **ECONNREFUSED** (RST), it returns true. Any other error, or a drop, returns false.
3. Gotchas:
   - The worst-case time is **about 2× timeout**, because the ICMP loop and the TCP fallback each use the full timeout.
   - Hosts that firewall ICMP and silently drop port 7 (Windows Firewall defaults, many Proxmox/pfSense setups) show as **DOWN even when they're up**.
   - It returns only a boolean, with no RTT. You'd have to time it yourself.
   - Exceptions are swallowed, so you get no error reason.
   - It may be subject to the local-network permission (§0).

**Recommendation for the checks engine:**
- **HTTP (default for web services):** an OkHttp `GET` (not HEAD; some apps 405 or misbehave on HEAD, though a 405 still counts as UP under the "<500" rule) with `Range: bytes=0-0` or a small read cap. Measure time-to-headers. This also exercises TLS and the pin.
- **TCP:** time a `Socket().connect(InetSocketAddress(ip, port), timeout)` on the service's real port. Treat ECONNREFUSED as "host up, service down" and show that as a distinct error string.
- **REACH (devices with no service port, e.g. a sleeping PC):** run ICMP through `isReachable(timeout/2)`, then a TCP probe on 80/443 (as specced) plus any user-configured port such as 3389, 22, or 47989 for Sunshine. Run the probes in parallel and take the first success. Document that REACH is best-effort.
- Time everything with `SystemClock.elapsedRealtimeNanos()`. Resolve hosts through the LanGate `Dns` first, so all probes connect to an already-vetted IP literal.

Sources: https://android.googlesource.com/platform/libcore/+/refs/heads/main/ojluni/src/main/java/java/net/Inet6AddressImpl.java (lines ~174–300) · https://android.googlesource.com/platform/system/core/+/refs/heads/main/rootdir/init.rc (ping_group_range)

---

## 2. Self-signed certificate pinning (WebView + OkHttp)

**Verdict: ⚠️ Feasible for self-signed and untrusted certs. Three limits need design work: the leaf-only cert, valid certs never reaching the callback, and service workers.**

### 2a. WebView: what `onReceivedSslError` gives you
- `SslError.getCertificate()` → `SslCertificate`. **`SslCertificate.getX509Certificate()` is API 29+**, which is fine with minSdk 31. Compute `MessageDigest.getInstance("SHA-256").digest(x509.encoded)` for the fingerprint, and read issuer, subject, notBefore, and notAfter from the X509 object.
- **You get the leaf only, not the chain.** Chromium's `AwContentsClientBridge::AllowCertificateError` passes only `cert->cert_buffer()`, the leaf DER, to Java. So pin the **leaf SHA-256**, or the leaf's SPKI hash, and do the same in OkHttp so the two sides match.
- **It fires for subresources and sub-frames too, not just the main frame.** `content::SSLManager::OnSSLCertificateError` handles every frame-associated request, with an `is_primary_main_frame_request` flag, and `AwContentBrowserClient::AllowCertificateError` forwards all of them to the app. **Always use `error.url`'s host** (not `view.url`) for the pin lookup, because a subresource can come from a different host.
- **Service-worker requests with cert errors are denied silently.** They have no WebContents, so `SSLManager` calls `DenyRequest()` and the app never sees a callback. Expect SW registration and offline features to fail on self-signed hosts. Home Assistant's frontend still works without its service worker. Document it as a known limitation.
- **Caching of proceed():** `AwSSLHostStateDelegate` keeps an **in-memory** map per BrowserContext (so per Profile, see §3). The key is `host → {chain SHA-256 fingerprint → error code}`.
  - A **changed cert does not match the cache**, so the callback fires again. Mismatch detection therefore works without extra effort.
  - The cache isn't persisted, so you get one callback per host per process start, and the app re-checks against Room.
  - Once a host serves a valid cert, its exceptions are revoked (`SSLManager::DidStartResourceResponse`).
  - Call `WebView.clearSslPreferences()` on re-pin or unpin.
- **Valid certs never reach the callback.** If a host's cert chains to a trusted anchor (system CA, a user CA the NSC trusts, a Let's Encrypt cert on a split-DNS domain), `onReceivedSslError` is never called, so the WebView **can't enforce a pin on it**. Mitigations:
  - (a) Pre-flight with the pinned OkHttp client before every `loadUrl` (see TOFU flow below).
  - (b) After commit, compare `WebView.getCertificate()` (main frame only) in `onPageCommitVisible`. On a mismatch, `stopLoading()` and show the mismatch screen.
  - (c) Treat CA-trusted hosts as "trusted CA" mode rather than pinned (see §4).
- **Play policy:** the platform docs now say apps "should always call cancel() and never proceed", and Play's static scan has historically flagged `proceed()` in `onReceivedSslError`. Pin-gated proceed is defensible. It's fine for GitHub/Obtainium releases, but it's a **Play review risk**. Keep the `proceed()` call strictly behind the pin comparison and explain it in the listing.

### 2b. Recommended TOFU flow (one source of truth = OkHttp)
1. **Pre-flight.** Before the first WebView load of `host:port`, open a TLS handshake with a **capturing TrustManager**. It records the chain and then throws, so nothing is trusted and no request is sent.
2. **Approve.** Show issuer, subject, validity, SHA-256 (formatted `AB:CD:…`), and SANs. On approval, store a `CertPin(host:port, sha256(leaf), approvedAt, notAfter)`. Key pins by **host + port**, since one IP often runs several services with different certs.
3. **OkHttp.** For pinned hosts, accept only `sha256(chain[0]) == pin`. Use constant-time compare (`MessageDigest.isEqual`).
4. **WebView.** In `onReceivedSslError`, `proceed()` only if `error.primaryError` is `SSL_UNTRUSTED`, `SSL_IDMISMATCH`, or (optionally) `SSL_EXPIRED`, **and** the leaf hash equals the pin for `Uri.parse(error.url)`'s host+port. Otherwise `cancel()`, and if a pin exists but doesn't match, route to the "cert changed" screen showing old vs new.
5. **Unknown subresource host.** A subresource from an *unpinned* allowlisted host gets `cancel()`, plus a non-blocking snackbar "Resource from X blocked: approve its certificate?". Never prompt from inside the callback, and never block the callback while waiting for the user.
6. Show the pin's notAfter in the cert panel, and warn before expiry, because a renewed self-signed cert is a new pin.

### 2c. OkHttp side
- **`CertificatePinner` alone won't work.** It runs *after* normal chain validation, so a self-signed cert fails before pinning is consulted. You need a custom `X509TrustManager`.
- **The cleanest pattern is one derived client per host.** Use `baseClient.newBuilder().sslSocketFactory(ctx.socketFactory, PinTrustManager(hostKey)).hostnameVerifier { h, _ -> h == expectedHost }.build()` and cache it per host. Derived clients share the dispatcher and connection pool. OkHttp's `Address` equality includes the sslSocketFactory and hostnameVerifier, so connections never leak between hosts with different trust.
- **Hostname verification:** self-signed homelab certs often lack a SAN for the IP. For leaf-pinned hosts the exact-leaf pin is stronger than hostname matching, so skip SAN checks for **pinned hosts only**. For CA-trusted hosts, keep `OkHostnameVerifier`.
- Read expiry and fingerprint for the dashboard from `response.handshake?.peerCertificates` (spec §5), so you don't need a separate TLS probe.
- Alternative: one client with an `X509ExtendedTrustManager` that takes the host from `(socket as SSLSocket).handshakeSession.peerHost`. It works with Conscrypt, but it's more fragile. I recommend the per-host client.

Sources: https://developer.android.com/reference/android/webkit/WebViewClient#onReceivedSslError(android.webkit.WebView,%20android.webkit.SslErrorHandler,%20android.net.http.SslError) · https://developer.android.com/reference/android/net/http/SslCertificate#getX509Certificate() · Chromium: `android_webview/browser/aw_contents_client_bridge.cc`, `aw_content_browser_client.cc`, `aw_ssl_host_state_delegate.cc`, `content/browser/ssl/ssl_manager.cc` (https://chromium.googlesource.com/chromium/src/+/main/) · https://square.github.io/okhttp/4.x/okhttp/okhttp3/-certificate-pinner/

---

## 3. Per-service cookie isolation in WebView

**Verdict: ✅ Use the androidx.webkit Profile API (MULTI_PROFILE). Reject the multi-process and data-directory approaches.**

- Without profiles, `CookieManager` / WebStorage / cache are **app-global**: one default profile per process.
- **Profile API** (androidx.webkit ≥ 1.9.0; **latest stable is 1.18.0, released 2026-11-18**): `ProfileStore.getInstance().getOrCreateProfile("svc-<uuid>")`, then `WebViewCompat.setProfile(webView, name)`. Each profile has its own `CookieManager`, `WebStorage`, `GeolocationPermissions`, and `ServiceWorkerController`, and they **persist on disk across restarts**, which meets the spec's "cookies persist" requirement.
  - Constraints: `setProfile` must be called on the UI thread, **before anything else** (before `loadUrl` or `evaluateJavascript`, and before `getProfile`), only once per WebView, and it throws if the WebView already navigated. Create a fresh WebView per service; never reuse one across services.
  - Gate the call with `WebViewFeature.isFeatureSupported(MULTI_PROFILE)`. androidx's check requires multi-process WebView, which is on by default on Android 8+. The docs give no fixed minimum WebView version. Support landed in Chromium around late 2023, so any WebView on an Android 16/17 Fold 8 will have it. The fallback is only for odd devices in the public release: use the default profile, and show "cookie isolation unavailable" in About.
  - Use `ProfileStore.deleteProfile(name)` when a service is deleted. Only do it while no WebView uses that profile, or it throws.
  - Call `profile.cookieManager.flush()` in `onPause` / `onStop`.
  - Bonus: the SSL-proceed cache (§2a) is also per profile, so a decision for service A never leaks into B.
- **Rejected alternatives:**
  - `WebView.setDataDirectorySuffix()` (API 28): **one suffix per process**, set before the first WebView use, and it can't be changed. Isolation would then need one manifest-declared `:webN` process per service. That means a fixed count, a large memory cost, and the WebView must live in an Activity in that same process, which breaks the in-pane browser in the list-detail layout.
  - Swapping cookies in and out of the global CookieManager: lossy. `getCookie()` returns only `name=value`, dropping HttpOnly, path, and expiry, so it breaks logins.

Sources: https://developer.android.com/jetpack/androidx/releases/webkit · https://developer.android.com/reference/androidx/webkit/WebViewCompat#setProfile(android.webkit.WebView,java.lang.String) · https://developer.android.com/reference/androidx/webkit/ProfileStore · https://developer.android.com/reference/androidx/webkit/WebViewFeature#MULTI_PROFILE · androidx `WebViewFeatureInternal.java` (MULTI_PROFILE requires MULTI_PROCESS) · https://developer.android.com/reference/android/webkit/WebView#setDataDirectorySuffix(java.lang.String)

---

## 4. Importing a user's own local CA, scoped to the allowlist

**Verdict: ⚠️ Feasible. For OkHttp it's clean. For WebView, validate in `onReceivedSslError` with CertPathValidator against imported anchors (user imports root + intermediates).**

- **Network Security Config can't do runtime import.**
  - `<trust-anchors>` takes `src="system"`, `src="user"`, or `@raw/` resources bundled at build time.
  - `<domain-config>` takes static domain names known at build time. It has no CIDR or IP-range matching, and an IP literal can only match exactly.
  - So you can't add an anchor, or a scope for user-entered hosts, at runtime.
  - **One useful static trick:** `<domain-config><domain includeSubdomains="true">lab</domain><trust-anchors><certificates src="system"/><certificates src="user"/></trust-anchors></domain-config>`, with `base-config` trusting system CAs only. That scopes Settings-installed user CAs to `*.lab` names for both OkHttp and WebView, because **WebView verifies through the platform `TrustManagerFactory` (Chromium `X509Util`), so it honors the app's NSC**. It doesn't cover IP-addressed hosts.
- **Installing a CA into Android's user store:** since Android 11 apps can't do this through `KeyChain.createInstallIntent()`. The user has to do it manually in Settings → Security → Encryption & credentials. That's fine for SETUP.md, but it's not an in-app flow.
- **Recommended: in-app import (file picker via SAF, PEM/DER, allow a bundle of root + intermediates)**, stored in Room plus app-private storage (it's public data, not a secret). Show the CA's subject and SHA-256 and require confirmation.
  - **OkHttp:** for hosts in "trusted CA" mode, build an in-memory `KeyStore` with the imported roots → `TrustManagerFactory` → standard PKIX validation. Keep normal hostname verification (`OkHostnameVerifier`); a real CA-issued cert should have correct SANs. Only allowlisted hosts ever get this client, which gives the scoping.
  - **WebView:** it can't use a custom TrustManager. A CA-signed cert unknown to the system arrives as `SSL_UNTRUSTED` in `onReceivedSslError` with **only the leaf**. Validate with `CertPathValidator.getInstance("PKIX")`, using `PKIXParameters(importedRoots)` with revocation disabled. Add imported intermediates through a `CertStore` collection, or build the path manually. Then check the validity dates and that the error URL's host matches the leaf SANs. Proceed only if all of that passes **and** the host is allowlisted.
    - Root→leaf CAs like mkcert work directly.
    - Root→intermediate→leaf CAs like step-ca need the user to import the intermediate too. Tell them so in the import UI.
- **Pin modes per host, as an improvement to spec rule 4.** Pinning the leaf for every host breaks often with ACME or step-ca certs, which renew automatically (step-ca defaults to 24 h; Let's Encrypt lifetimes are shrinking). Offer three modes:
  1. **Leaf pin** (default for self-signed),
  2. **Trusted local CA** (imported anchor, validated as above),
  3. **System-trusted** (public CA on a split-DNS domain).
  Show the mode on the lock icon and in the cert panel.

Sources: https://developer.android.com/privacy-and-security/security-config · https://developer.android.com/work/versions/android-11 (CA install change) · Chromium `net/android/java/src/org/chromium/net/X509Util.java` (default TrustManagerFactory) and `AndroidNetworkLibrary.java` (`isCleartextPermitted` → NSC) · https://developer.android.com/reference/java/security/cert/CertPathValidator

---

## 5. Glance widget + Quick Settings tiles

**Verdict: ✅ Feasible, with constraints on update frequency and how actions run network calls.**

**Glance:** latest stable is **`androidx.glance:glance-appwidget` 1.2.0** (2026-08-26; 1.3.0 is in alpha).
- `updatePeriodMillis` can't go below **30 min**. Set it to `0`, and push updates with `LabDeckWidget().updateAll(context)` from (a) the app after each check cycle while it's open, and (b) the 15-min background `CoroutineWorker`. The docs suggest WorkManager for anything more frequent than 30 min and warn against per-minute updates. So the widget will show **"as of HH:MM"**, never live data. Show the timestamp on the widget.
- Widget data should come from Room or DataStore, never from network calls inside `provideGlance`, which keeps rendering fast and offline-safe.
- The **Wake PC button** uses `actionRunCallback<WakeAction>()`. In the callback, enqueue **expedited** `OneTimeWorkRequest` (`setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)`) to send the WOL packet and poll, rather than doing the networking inline.
- Android 16 now applies job **runtime quotas** to WorkManager in every standby bucket, including jobs started while the app was visible. Keep workers short: one pass of checks with tight timeouts, a hard cap of about 60 s, and log `WorkInfo.stopReason`.
- One UI's "sleeping/deep sleeping apps" can still stop background work. SETUP.md should tell users to set LabDeck's battery mode to "Unrestricted" if they want background alerts.
- Optional polish: generated widget previews (API 35+) for the One UI widget picker.

**Quick Settings tiles ("Wake PC", "Pause AdGuard"):**
- `TileService` must be exported and protected by `android.permission.BIND_QUICK_SETTINGS_TILE`. That's a service protection attribute, not a requested permission, so it doesn't conflict with rule 9.
- **Android 14+ (API 34):** `startActivityAndCollapse(Intent)` is deprecated and **throws `UnsupportedOperationException`**. Use `startActivityAndCollapse(PendingIntent)` with `FLAG_IMMUTABLE` on API 34+, and the Intent overload on 31–33.
- **`StatusBarManager.requestAddTileService(...)` (API 33+)** prompts the user to add the tile. The app must be in the foreground, the system may auto-deny after repeated denials, and the result comes back through a callback. Put "Add Quick Settings tile" buttons in Settings.
- `onClick` runs in the app process. For a short action, launch a coroutine and update the tile state (`Tile.STATE_ACTIVE` / subtitle "Paused 10m"). For longer flows like Wake → poll 90 s, enqueue expedited work and post a notification on completion.
- **Respect the app lock and state-changing re-auth:** if `isLocked`/`isSecure`, wrap the action in `unlockAndRun {}`. If the user turned on "re-auth before state-changing actions", the tile should open a biometric-prompt activity through `startActivityAndCollapse(PendingIntent)` instead of acting directly.
- Add `TOGGLEABLE_TILE` meta-data for Pause AdGuard (it toggles), and `TILE_CATEGORY` (new in 36.1).
- Also needs the §0 local-network permission, which carries over to background and tile work once granted.

Sources: https://developer.android.com/jetpack/androidx/releases/glance · https://developer.android.com/develop/ui/compose/glance/glance-app-widget · https://developer.android.com/develop/ui/views/appwidgets/advanced · https://developer.android.com/reference/android/service/quicksettings/TileService · https://developer.android.com/reference/android/app/StatusBarManager#requestAddTileService(android.content.ComponentName,%20java.lang.CharSequence,%20android.graphics.drawable.Icon,%20java.util.concurrent.Executor,%20java.util.function.Consumer%3Cjava.lang.Integer%3E) · https://developer.android.com/about/versions/16/behavior-changes-all (JobScheduler quota) · https://developer.android.com/topic/performance/power/power-details · https://developer.android.com/jetpack/androidx/releases/work (WorkManager 2.12.0 stable)

---

## 6. Other spec items: infeasible or better approaches

| # | Spec item | Issue | Recommendation |
|---|---|---|---|
| 6.1 | §2.1 "every request incl. WebView goes through LanGate, resolved IP must be private" | WebView does its own DNS, so the app **can't** enforce the resolved-IP check on WebView loads. `shouldInterceptRequest` sees subresource URLs (off the UI thread) but **not WebSockets** (HA, Proxmox noVNC, and Uptime Kuma all use WS). Checking before `loadUrl` leaves a time-of-check/time-of-use gap. | **Baseline:** `shouldOverrideUrlLoading` (navigations) plus `shouldInterceptRequest` (return an empty 403 `WebResourceResponse` for non-allowlisted hosts) plus resolving the host through LanGate before load. Document the leftover risk. **Strong option (Phase 7+):** an in-app loopback HTTP/CONNECT proxy that enforces LanGate on resolved IPs, set with androidx.webkit `ProxyController.setProxyOverride` (feature `PROXY_OVERRIDE`). It covers WS and every subresource, and TLS stays end-to-end so pinning is unaffected. Bind to 127.0.0.1 on a random port, and accept only allowlisted targets. |
| 6.2 | §2.9 permission list | Besides `ACCESS_LOCAL_NETWORK` (§0), the **manifest merger adds** permissions from libraries: WorkManager (`WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`) and androidx.biometric (`USE_FINGERPRINT`). | Restate the rule as "app declares only X; library-merged permissions are listed in NOTES.md". Don't `tools:node="remove"` WorkManager's permissions; that breaks rescheduling after reboot and long-running workers. Add a CI check that diffs the merged manifest's permissions against an approved list. |
| 6.3 | §6.3 downloads through DownloadManager | DownloadManager runs in the **system download provider**. It bypasses LanGate and the pins (it rejects self-signed certs), can't see the per-service profile cookies, so authenticated downloads fail, and may be blocked by local-network rules. | Download through the pinned, LanGate-gated OkHttp client, passing `Cookie` from `profile.cookieManager.getCookie(url)`. Save with SAF `ACTION_CREATE_DOCUMENT` or a MediaStore Downloads insert, behind a confirm, with progress in a notification. |
| 6.4 | §6.4 launch Moonlight `com.limelight` | Android 11+ package visibility: `getLaunchIntentForPackage` returns null without a `<queries>` entry. | Add `<queries><package android:name="com.limelight"/></queries>`. Make the target package configurable (forks such as Artemis exist), with no personal info. |
| 6.5 | §7 HA WOL with `broadcast_address` = PC's own IP (unicast); Tools WOL "direct unicast" | Unicast WOL to a sleeping PC's IP often fails once the router's ARP entry expires, because nothing answers ARP for a sleeping host. | Default to the **subnet-directed broadcast** (e.g. x.x.x.255, from LinkProperties). Offer unicast as an option, and suggest a static ARP or DHCP reservation in SETUP.md. Same for HA (`broadcast_address: 192.168.1.255`). |
| 6.6 | §2.1 allowlist = private IPs + `*.lab` only | Many homelabbers use real domains with split DNS and Let's Encrypt wildcard certs (`*.home.example.com` → 192.168.x). `.lab` is an unregistered TLD, and `.internal` is the reserved one (ICANN 2024). | Allow **user-added domain suffixes** (default `.lab`, `.internal`, `.home.arpa`, `.local`) that **still must resolve to a private IP**. This keeps the rebinding guard and makes the public release usable. |
| 6.7 | `.lab` resolution | When Android **Private DNS is on "strict"** (e.g. dns.google), the system resolver can't resolve LAN-only names, so OkHttp and WebView both fail. | OkHttp: a custom `Dns` that can query a user-set LAN resolver (UDP/53; e.g. with minidns/dnsjava, check they make no outside calls). WebView can't use it unless you go with the 6.1 proxy, which can resolve with the same Dns. Explain this in SETUP.md. |
| 6.8 | Tools: LAN scan "live hosts" | Android 10+ blocks `/proc/net/arp` and MACs of other hosts, so the scan can't fill in a MAC for WOL. Pinging 254 hosts in parallel needs a concurrency cap. | TCP-connect plus ICMP scan with about 32 concurrent probes. MAC entry stays manual (or comes from the HA/router integration). |
| 6.9 | Fold behavior: "unfolding keeps WebView without reloading" | By default, folding or unfolding triggers a config change that recreates the Activity and destroys the WebViews. | Declare `android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation|density|keyboardHidden"` on the main activity, and keep the 3-WebView LRU in an Activity-scoped holder outside Compose recomposition (use `AndroidView` with a stable instance). Android 17 also **ignores orientation/resizability opt-outs on large screens** for target 37, so layouts must adapt to any window size (desktop mode included). |
| 6.10 | §5 "paused in battery saver" | WorkManager has no battery-saver constraint (`requiresBatteryNotLow` is a different thing). | Check `PowerManager.isPowerSaveMode` at the start of `doWork()` and return early. Also check "home or VPN" there; WorkManager can't express that either. |
| 6.11 | §3 OkHttp `Interceptor` + `Dns` for LanGate | Both are good, but redirects can switch hosts after the interceptor runs. | Use a **network interceptor** (it runs per redirect hop) plus `Dns` (it runs per connection). Turn off `followSslRedirects` across hosts, or check each hop. |
| 6.12 | §2.7 WebView privacy | Correct as specced: `android.webkit.WebView.EnableSafeBrowsing=false` and `android.webkit.WebView.MetricsOptOut=true` meta-data. Also: `setAllowFileAccess(false)` (default since API 30), `setAllowContentAccess(false)`, and `CookieManager.setAcceptThirdPartyCookies(view,false)`, called on each profile's CookieManager. Avoid `addDocumentStartJavascript` and `addWebMessageListener` for the same reason as `addJavascriptInterface`. | No change. |
| 6.13 | §2.8 cleartext | WebView honors NSC cleartext through `NetworkSecurityPolicy.isCleartextTrafficPermitted(host)`, so `base-config cleartextTrafficPermitted="true"` works for both, and code-level LanGate does the real gating (as specced). | No change. |

---

## Headline recommendations (TL;DR)
1. **Add `ACCESS_LOCAL_NETWORK`** (runtime, Android 17 / target 37). Without it, the app can't reach the LAN at all once it targets the latest SDK. Spec §2.9 needs an amendment, and onboarding needs a permission step.
2. **REACH:** `isReachable` uses ICMP ping sockets, then TCP port 7. It's unreliable. Rely on HTTP GET and TCP-connect to the real port, and keep REACH best-effort with parallel probes.
3. **Pinning:** WebView gives you the **leaf only**. The callback fires for subresources as well as the main frame, and the cache is per host, per cert, in memory. Pin the leaf SHA-256 keyed by host:port, use OkHttp as the source of truth with a per-host client + custom TrustManager, and check before every WebView load. CA-valid certs never reach `onReceivedSslError`, and service workers fail on self-signed hosts. Add pin modes: leaf / local CA / system.
4. **Cookies:** use the androidx.webkit **Profile API** (`webkit:1.18.0`), one profile per service, gated on `MULTI_PROFILE`. Skip `setDataDirectorySuffix` and multi-process.
5. **User CA:** import in-app. OkHttp gets a KeyStore-backed TrustManager. WebView gets `CertPathValidator` in `onReceivedSslError` (the user imports intermediates too). Use the NSC `lab` domain-config only for Settings-installed CAs.
6. **Widget and tiles:** Glance 1.2.0 with push updates from workers (no faster than every 15 min in the background, "as of" time shown). Tiles use `startActivityAndCollapse(PendingIntent)` on 34+, `requestAddTileService` on 33+, and `unlockAndRun` for actions. Android 16 job quotas mean workers must stay short.
7. **Also fix:** DownloadManager → OkHttp downloads; `<queries>` for Moonlight; broadcast WOL as the default; user-defined private domain suffixes; WebView WebSockets bypass `shouldInterceptRequest` (consider a loopback proxy through `ProxyController`); configChanges for fold continuity.
