# LabDeck Design Brief

**Date:** 2026-11-30  
**Product:** LabDeck, a native Android LAN-only homelab dashboard  
**Platform:** Kotlin, Jetpack Compose, Material 3 (with selected Expressive tactics)  
**Target devices:** Any Android phone or tablet. Layout follows window size: one column below 800×480 dp, list-detail at or above it. Foldables get optional hinge handling. The Galaxy Z Fold is a test device, not the design target.  
**Companion to:** `SPEC.md`

This brief is opinionated. Where Material 3, popular dashboards, and the LabDeck spec disagree, it picks a direction and says why. Implementers should treat the tokens and measurements in this file as the source of truth for visuals.

---

## 1. Design thesis

LabDeck should feel like a precision instrument, not a toy launcher and not a generic Material tutorial app. The best self-hosted dashboards succeed because they make health obvious in one glance, give every service a stable identity, and stay calm in the dark. The best Android apps in this space (Home Assistant Companion, nzb360, Tailscale, PVE Manager) succeed because they are native: adaptive on a Fold, dense without being cramped, and typographically strict.

Three rules:

1. **Status is a sentence, never a color.** Every state has a word, an icon, and a chip shape. Color is reinforcement only.
2. **Dark is the home key.** Surfaces are deep and cool, the purple accent is used sparingly, and data is set in a monospaced figure font so numbers line up.
3. **Expression is rationed.** This is an operations tool. Use Material 3 Expressive typography, containment, and foldable layouts. Do not use bouncy motion or decorative shapes on every screen.

---

## 2. What the best-looking dashboards actually do

### Homepage (gethomepage.dev)

The cleanest general model for LabDeck cards. Services live in named groups; cards are equal height; a “hairline” style replaces drop shadows with a thin border that brightens on hover. Values and labels are typographically split: **Manrope** for names, **IBM Plex Mono** for stats, clocks, and status tags (`font: plexData`). Both fonts are bundled so the dashboard never fetches type from the network. Widget “blocks” inside a card are label/value pairs, with a “refined” option that makes the value heavier.

Takeaways: hairline cards on dark surfaces; grouped sections; tabular figures for latency and cert age; no CDN fonts.

Sources: [Homepage settings](https://gethomepage.dev/configs/settings/), [Homepage repo](https://github.com/gethomepage/homepage/).

### Homarr 2.0

A board of containers (groups that nest and collapse), a serious theme system (presets such as Tokyo Night, Nord, Catppuccin, Linear, Raycast, shadcn), and a six-stage first-run studio. Live widgets and a header that can hold shortcuts. Mobile gets its own layout rather than a squashed desktop board.

Takeaways: collapse-and-reorder groups; a real onboarding studio for first-time users; shortcuts in the header, not hidden in menus.

Sources: [Homarr 2.0 blog](https://homarr.dev/blog/2026/09/03/homarr-2.0/), [Homarr theme editor PR](https://github.com/homarr-labs/homarr/pull/7468).

### Dashy

Sectioned tiles with a small status indicator and response time on inspect. Multiple layouts, including a minimal start-page view and a workspace view. **Status accessibility is optional today** (`statusCheckAccessibility` adds shapes for color-blind users). That option should be LabDeck’s default, always on. Dashy also auto-fetches favicons — LabDeck must not. Search and keyboard filtering are first-class, which matters once the card count grows.

Sources: [Dashy](https://dashy.to/), [Dashy configuring](https://dashy.to/docs/configuring/), [Dashy repo](https://github.com/lissy93/dashy/).

### Heimdall

The classic “app tile”: a fixed 280×90 horizontal card, 60×60 icon box, name, optional live stats, category sections. The important craft lesson is **consistent icon boxing**. Mixing SVGs with intrinsic sizes made some logos look tiny until they pinned icons to a fixed box with `object-fit: contain`. Glassmorphism over a wallpaper looks dated on a phone and fights contrast; do not copy the frosted-photo background.

Sources: [Heimdall SCSS](https://github.com/linuxserver/Heimdall/blob/master/resources/assets/sass/_app.scss), [icon sizing fix](https://github.com/linuxserver/Heimdall/pull/1583).

### Glance (glanceapp)

Typography-first, not icon-grid-first. A dark HSL background around `225 14 15` (~`#21242C`), tight columns, high information density without chrome. Themes (Catppuccin, Dracula, Gruvbox) stay restrained. LabDeck is more of a service switchboard than an RSS start page, so we borrow the typographic quiet and not the three-column widget magazine.

Sources: [Glance repo](https://github.com/glanceapp/glance/), [Glance themes](https://github.com/glanceapp/glance/blob/main/docs/themes.md).

### Organizr

A tabbed workspace that frames other apps. Less relevant for card anatomy, useful as a reminder that the in-app browser is a workplace, not a decoration. Keep the browser chrome slim and persistent.

Source: [Organizr](https://github.com/causefx/Organizr).

### Uptime Kuma

The signature visual in this whole category: a **heartbeat bar** of rounded status pills (up `#5CDD8B`, down `#DC3545`, pending `#F8A306`, maintenance `#1747F5`). The main app is already list-detail: monitors on the left, history on the right. Hover/inspect reveals the timestamp. Longer ranges bucket checks but never hide a down sample. This is the right language for LabDeck’s 24h and 7d uptime bars, and for a compact “fleet strip” in the dashboard header.

Sources: [Uptime Kuma](https://github.com/louislam/uptime-kuma), [HeartbeatBar.vue](https://github.com/louislam/uptime-kuma/blob/master/src/components/HeartbeatBar.vue).

### Grafana (2026 visual refresh)

Deeper, more opinionated grays; brand color used sparingly; **hairline borders and slightly larger radii** on panels; typography that uses weight, not only size, for hierarchy; orange (their brand) reserved so it stays meaningful. Charts are quiet: thin series, a clear threshold, muted axes. LabDeck should treat purple the way Grafana now treats orange.

Sources: [Grafana visual UI refresh](https://grafana.com/whats-new/2026-10-26-grafana-visual-ui-refresh/), [Grafana typography](https://github.com/grafana/grafana/blob/main/packages/grafana-data/src/themes/createTypography.ts).

### Mobile apps

- **Home Assistant Companion.** Compose + a real design system on top of Material 3: theme applied once, no hardcoded colors, spacing tokens (`HADimens`), previews for every major state, snackbars not toasts. New widgets are Glance-only. Copy this engineering discipline even if we do not copy HA’s blue.
- **nzb360.** The gold standard for “homelab on a phone.” Dashboard 2.0 is a card workspace; on foldables and tablets the bottom bar becomes a **navigation rail** (user-disableable). Dense, customizable, clearly native.
- **Tailscale.** Restrained Material 3 with explicit semantic colors for success, warning, and health — not everything is the brand color. Status has a dedicated health surface.
- **PVE Manager.** Glance widgets at small, medium, and large sizes, with offline-cache fallback and obvious power actions. The pattern for LabDeck’s widget sizes.
- **Gotify / Gotify+.** Message cards, filter chips, Material You. Useful for notification rows and quiet-hours settings, not for the dashboard itself.
- **Uptime Kuma mobile clients.** They work because they keep the heartbeat bar. Do the same in service detail.

Sources: [HA Compose design system](https://contributors.home-assistant.io/companion/android/compose/), [nzb360 v20.2](https://www.reddit.com/r/nzb360/comments/1j8vtsk/new_release_v202/), [nzb360](https://nzb360.com/), [Tailscale Android theming](https://deepwiki.com/tailscale/tailscale-android/3.3-shared-ui-components-and-theming), [PVE Manager](https://teahache.github.io/PVE-Manager/).

### Material 3 Expressive

Expressive adds emphasized type styles, a richer shape scale, and spring motion (expressive vs standard schemes). Google’s own research is clear: start from the product’s job, do not break familiar patterns, and do not flood every screen with tactics. A banking or ops surface should stay calmer than a media app. Use containment, hierarchy, and foldable canonical layouts. Use the **standard** motion scheme as the default. Allow one or two hero moments, not one per screen.

Sources: [M3 typography](https://m3.material.io/styles/typography), [M3 motion](https://m3.material.io/styles/motion/overview/how-it-works), [M3 shape](https://m3.material.io/styles/shape), [M3 color roles](https://m3.material.io/styles/color/roles), [Expressive research](https://design.google/library/expressive-material-design-google-research), [Compose M3](https://developer.android.com/develop/ui/compose/designsystems/material3).

---

## 3. Brand and tone

**Voice:** quiet, precise, confident. Copy is short and literal: “1 service down”, not “Uh-oh!”. Buttons are verbs: “Add service”, “Re-pin certificate”, “Wake PC”.

**Accent:** graphite violet, `#A99BFA` in dark and `#5A43DB` in light. It is used for selection, the focused control, branded marks, and the app icon. It is never used for UP, SLOW, or DOWN.

**Surfaces:** neutral graphite grey, not violet-tinted and not pure `#000000`. Depth comes from the explicit container steps and hairline outlines. Tonal elevation does not tint those greys.

**Name in the UI:** “LabDeck” in the header and About screen. No tagline on every page. First-run may use one line: “Your homelab, on your LAN.”

---

## 4. Color tokens

Graphite, shared with the HomeLab Notebook app. Only the color tokens change from the earlier violet Fidelity scheme. Layout, shapes, Manrope, IBM Plex Mono, hairline cards, and status-chip shapes stay. `surfaceTint` is transparent so elevation does not wash the greys violet. Material You stays an opt-in toggle and is off by default.

Implement as a `LabDeckColors` / `ColorScheme` in Compose. Do not scatter hex literals in UI code.

Ratios below are WCAG relative-luminance contrast. Text pairs are AA at 4.5:1 or better. The hairline greys are the specified graphite values and sit under 3:1 against the card; they are borders, not text.

### 4.1 Dark (default)

| Role | Hex | Contrast |
| --- | --- | --- |
| `background` | `#0F1012` | |
| `surface` / `surface_container_lowest` | `#141518` | |
| `surface_container_low` | `#16171A` | Header wells |
| `surface_container` | `#18191C` | Cards |
| `surface_container_high` | `#212226` | |
| `surface_container_highest` / `surface_variant` | `#2A2B30` | |
| `surface_dim` | `#0F1012` | |
| `surface_bright` | `#3A3B42` | |
| `on_surface` / `on_background` | `#EDEDEF` | 16.3:1 on background, 15.6:1 on surface, 15.0:1 on card, 13.6:1 on high |
| `on_surface_variant` | `#A3A4AB` | 7.7:1 on background, 7.3:1 on surface, 7.1:1 on card, 6.4:1 on high |
| `outline` | `#3A3B42` | 1.6:1 on card (hairline, not text) |
| `outline_variant` | `#2A2B30` | Default card hairline |
| `primary` | `#A99BFA` | 7.9:1 on background, 7.3:1 on card |
| `on_primary` | `#111018` | 7.9:1 on primary |
| `primary_container` | `#8270F2` | |
| `on_primary_container` | `#111018` | 5.0:1 on primary container |
| `secondary` | `#7FB2F5` | 8.0:1 on card, 8.6:1 for `#111018` on secondary |
| `on_secondary` | `#111018` | |
| `secondary_container` | `#1A2C44` | |
| `on_secondary_container` | `#EDEDEF` | |
| `tertiary` | `#8FD3C1` | 10.3:1 on card, 11.0:1 for `#111018` on tertiary |
| `on_tertiary` | `#111018` | |
| `tertiary_container` | `#1A3330` | |
| `on_tertiary_container` | `#8FD3C1` | |
| `error` | `#F48C84` | 7.5:1 on card, 8.0:1 for `#111018` on error |
| `on_error` | `#111018` | |
| `error_container` | `#3B1C1A` | |
| `on_error_container` | `#F48C84` | 6.5:1 on the error container |
| `inverse_surface` | `#F6F6F7` | Snackbars |
| `inverse_on_surface` | `#16171A` | |
| `inverse_primary` | `#5A43DB` | |
| `surface_tint` | transparent | No violet elevation tint |
| `scrim` | `#000000` at 50% | Dialogs |

### 4.2 Light

| Role | Hex | Contrast |
| --- | --- | --- |
| `background` | `#F6F6F7` | |
| `surface` / `surface_container_low` | `#FBFBFC` | |
| `surface_container_lowest` / `surface_container` | `#FFFFFF` | Cards |
| `surface_container_high` | `#EEEDF7` | |
| `surface_container_highest` / `surface_variant` / `surface_dim` | `#E3E3E8` | |
| `surface_bright` | `#FFFFFF` | |
| `on_surface` / `on_background` | `#16171A` | 16.6:1 on background, 17.3:1 on surface, 17.9:1 on card, 15.4:1 on high |
| `on_surface_variant` | `#565760` | 6.6:1 on background, 7.2:1 on card, 6.2:1 on high |
| `outline` | `#D1D1D8` | 1.5:1 on card (hairline, not text) |
| `outline_variant` | `#E3E3E8` | Default card hairline |
| `primary` | `#5A43DB` | 6.4:1 on card, 6.0:1 on background |
| `on_primary` | `#FFFFFF` | 6.4:1 on primary |
| `primary_container` | `#4330C0` | |
| `on_primary_container` | `#FFFFFF` | 8.7:1 on primary container |
| `secondary` | `#1B56AD` | 7.0:1 on card; white on secondary is 7.0:1 |
| `on_secondary` | `#FFFFFF` | |
| `secondary_container` | `#E7F0FB` | |
| `on_secondary_container` | `#1B56AD` | |
| `tertiary` | `#0F6E5A` | 6.2:1 on card; white on tertiary is 6.2:1 |
| `on_tertiary` | `#FFFFFF` | |
| `tertiary_container` | `#E4F6F1` | |
| `on_tertiary_container` | `#0F6E5A` | |
| `error` | `#B3261E` | 6.5:1 on card; white on error is 6.5:1 |
| `on_error` | `#FFFFFF` | |
| `error_container` | `#FDECEA` | |
| `on_error_container` | `#B3261E` | 5.7:1 on the error container |
| `inverse_surface` | `#141518` | |
| `inverse_on_surface` | `#EDEDEF` | |
| `inverse_primary` | `#A99BFA` | |
| `surface_tint` | transparent | No violet elevation tint |

Light system bars use a light appearance. The window background is `#F6F6F7`.

### 4.3 Semantic status (fixed; never from dynamic color)

These are custom roles, not Material You roles. They must be identical whether or not Material You is on. Each state still has its word, icon, and chip shape.

| Token | Dark | Light | Icon | Chip shape |
| --- | --- | --- | --- | --- |
| `status_up` | fg `#8FD3C1` on `#1A3330` | fg `#0F6E5A` on `#E4F6F1` | `check_circle` | Pill |
| `status_slow` | fg `#E8B86A` on `#3A2A10` | fg `#8A4B00` on `#FFF1DE` | `schedule` | 8dp |
| `status_down` | fg `#F48C84` on `#3B1C1A` | fg `#B3261E` on `#FDECEA` | `error` filled | 4dp |
| `status_unknown` | fg `#A3A4AB` on `#212226` | fg `#565760` on `#EEEDF7` | `help` | Dashed pill |
| `status_away` | same as unknown, icon `wifi_off` | | `wifi_off` | Dashed pill |

Up uses the palette teal (`#8FD3C1` dark, `#0F6E5A` light). Graphite has no separate green. That teal is at least 4.5:1 on every graphite surface in both themes (dark 8.2:1–11.1:1, light 4.8:1–6.2:1). Slow uses the warning color (`#E8B86A` dark, `#8A4B00` light). Down uses the error color. Unknown uses `on_surface_variant`. Info uses `secondary` (`#7FB2F5` dark, `#1B56AD` light).

Checked text contrast:

| Pair | Dark | Light |
| --- | --- | --- |
| Up word on card | 10.3:1 | 6.2:1 |
| Up word on chip | 7.9:1 | 5.5:1 |
| Slow word on card | 9.6:1 | 6.8:1 |
| Slow word on chip | 7.6:1 | 6.1:1 |
| Down word on card | 7.5:1 | 6.5:1 |
| Down word on chip | 6.5:1 | 5.7:1 |
| Unknown word on card | 7.1:1 | 7.2:1 |
| Unknown word on chip | 6.4:1 | 6.2:1 |

**Cert age** reuses the same roles: ≥15 days uses `on_surface_variant` text, no chip; 4–14 days uses `status_slow`; ≤3 days or expired uses `status_down`. That matches the spec’s notification thresholds.

**Latency** is `on_surface` in the data font when under the threshold; `status_slow` colors when over it; “—” in `on_surface_variant` when unknown.

### 4.4 Material You (optional, off by default)

When the user enables Material You:

- Dynamic color may replace `primary`, `secondary`, `tertiary`, and the surface/outline roles.
- Dynamic color **must not** replace `error*` or any `status_*` token.
- The DOWN outline, heartbeat down pills, and cert-critical chips stay on the fixed status palette.
- Widgets follow the same rule: surfaces and brand can be dynamic; status cannot.

This is the single most important theming constraint in the app. A red-tinted wallpaper must not turn “UP” into a reddish chip.

### 4.5 Scrims, ripples, charts

- Ripple: `on_surface` at 12% (dark) / 10% (light).
- Sparkline fill: current series color at 16% opacity.
- Threshold line on detail charts: `status_slow` at 70% opacity, 1dp dashed.
- Divider: `outline_variant`.
- Down card outline: 2dp `error`, drawn outside the hairline.

---

## 5. Typography

Bundle two SIL OFL fonts in the APK (no runtime font download, per the LAN-only rule):

- **Manrope** — UI type. Geometric, warm, and already proven on Homepage. Files: Regular 400, Medium 500, SemiBold 600, Bold 700. Include `OFL.txt`.
- **IBM Plex Mono** — data type. Latency, cert age, health counts, timestamps, IPs, ports, SHA-256 fingerprints, TLS subjects, sparkline and axis labels. Enable tabular figures (`FontFeatureSettings("tnum")`, `FontFeatureSettings("zero")` if available). Include `OFL.txt`. Do not use the reserved name “Plex” for a modified cut.

Fall back to `FontFamily.SansSerif` / `FontFamily.Monospace` if a test harness strips assets.

### 5.1 Scale

Use the Material 3 baseline sizes. Apply **emphasized** styles (heavier weight) only where listed.

| Style | Size / line | Tracking | Weight | Font | Where |
| --- | --- | --- | --- | --- | --- |
| Display Small *emphasized* | 36 / 44 | 0 | Manrope Bold 700 | Health fraction “11 / 12” in the dashboard header |
| Headline Small | 24 / 32 | 0 | Manrope SemiBold 600 | Onboarding titles, empty-state titles |
| Title Large | 22 / 28 | 0 | Manrope SemiBold 600 | Screen titles if no health header |
| Title Medium *emphasized* | 16 / 24 | 0.15 | Manrope SemiBold 600 | Service name on a card; selected nav label |
| Title Small | 14 / 20 | 0.1 | Manrope Medium 500 | Group headers, dialog titles |
| Body Large | 16 / 24 | 0.5 | Manrope Regular 400 | Settings rows, dialog body, onboarding body |
| Body Medium | 14 / 20 | 0.25 | Manrope Regular 400 | Card secondary text, lists |
| Body Small | 12 / 16 | 0.4 | Manrope Regular 400 | Helper text, legal, About |
| Label Large | 14 / 20 | 0.1 | Manrope Medium 500 | Buttons, nav destinations |
| Label Medium | 12 / 16 | 0.5 | Manrope Medium 500 | Status chip words, quick actions |
| Label Small | 11 / 16 | 0.5 | Manrope Medium 500 | Badges, “last checked” companion label |
| `DataLarge` (custom) | 22 / 28 | 0 | Plex Mono Medium 500 | Header health numbers if not using Display Small; widget health |
| `DataMedium` (custom) | 13 / 18 | 0 | Plex Mono Regular 400 | Latency, cert “84d”, tool results |
| `DataSmall` (custom) | 11 / 16 | 0 | Plex Mono Regular 400 | Sparkline/axis, fingerprints (allow wrap), widget meta |

Do not invent one-off sizes. If a style feels too large on the cover screen, switch to the next style down — do not set 15sp by hand.

### 5.2 Hierarchy on a card

- Name: Title Medium emphasized, one line, ellipsize at end.
- Meta (latency · cert): DataMedium, `on_surface_variant` (or status color as in 4.3).
- Status word: Label Medium, all caps is *not* used — sentence case (“Up”, “Slow”, “Down”, “Unknown”, “Away”). All caps is harder to read at 12sp and looks like a network-switch vendor UI.

---

## 6. Shape and spacing

### 6.1 Shape tokens

LabDeck uses a mostly rounded language with one sharp exception: the DOWN chip. That tension is deliberate (M3 Expressive shape guidance) and it is semantic only because it is always paired with the word and icon.

| Token | Radius | Used for |
| --- | --- | --- |
| `extraSmall` | 4dp | DOWN chip, tiny badges |
| `small` | 8dp | SLOW chip, text fields’ inner elements, icon-button ripple tight |
| `medium` | 12dp | Icon containers, text fields, menus |
| `large` | 16dp | **Service/device cards**, inner browser chips |
| `largeIncreased` | 20dp | Group wells, health header container, setting section cards |
| `extraLarge` | 28dp | Dialogs, bottom sheets, onboarding panels |
| `full` | 50% | UP chips, quick-action pills, FABs if any (we are not using a FAB on Dashboard) |

Widgets use the **system corner radius**, not `large`.

No decorative “cookie” or wavy shapes on cards, buttons, or navigation. Those belong in a media app, not an ops board.

### 6.2 Spacing (4dp grid)

Named tokens, in the spirit of Home Assistant’s `HADimens`:

| Token | Value |
| --- | --- |
| `space0` | 0 |
| `space1` | 4dp |
| `space2` | 8dp |
| `space3` | 12dp |
| `space4` | 16dp |
| `space5` | 20dp |
| `space6` | 24dp |
| `space8` | 32dp |
| `space10` | 40dp |
| `space12` | 48dp |

Practical application:

- Folded screen horizontal inset: 16dp.
- Unfolded list pane inset: 16dp; detail pane inset: 24dp.
- Space between cards in a group: 8dp.
- Space between groups: 16dp.
- Card inner padding: 16dp.
- Icon container to name: 12dp.
- Quick-action row item gap: 8dp.
- Bottom nav / rail content padding follows Material defaults.
- Min touch target: 48dp. Visual control height may be 32–40dp if the hit box is 48.

Density is tighter than Heimdall’s 20px tile margins and looser than a raw settings list. If a Fold cover feels cramped, drop card padding to 12dp at compact width — never shrink touch targets.

---

## 7. Iconography and licenses

### 7.1 Chrome icons

Use **Material Symbols** (Outlined, optical size 24, weight 400; filled only for selected nav and the DOWN status icon). Apache License 2.0. Bundle the vectors in `res/drawable`. Do not load them from fonts.google.com at runtime.

Source: [material-design-icons](https://github.com/google/material-design-icons) (Apache 2.0).

Navigation:

- Dashboard: `dashboard`
- Devices: `devices`
- Tools: `handyman`
- Settings: `settings`

Status: see §4.3. Browser: `lock`, `lock_open`, `gpp_maybe` for pin states. Quick actions: `skillet` is wrong — use `power_settings_new` (Wake PC), `pause_circle` (Pause AdGuard), `refresh` (Recheck all).

### 7.2 Service logos — bundling is allowed, fetching is not

Dashy and Homepage often pull favicons or CDN icon packs. That is incompatible with LabDeck’s “no outside contact” rule. Bundling is fine if the license is honored.

Two well-known packs:

| Pack | License | Trademark caveat | Verdict |
| --- | --- | --- | --- |
| [selfh.st/icons](https://github.com/selfhst/icons) | [CC BY 4.0](https://github.com/selfhst/icons/blob/main/LICENSE) | Logos still belong to their owners; no implied endorsement | **Preferred** for self-hosted product marks. Attribution required. |
| [homarr-labs/dashboard-icons](https://github.com/homarr-labs/dashboard-icons) | [Apache 2.0](https://github.com/homarr-labs/dashboard-icons/blob/HEAD/LICENSE) for the files; [license page](https://dashboardicons.com/license) confirms no trademark rights are granted | Same caveat | Acceptable alternative or supplement. Keep NOTICE. |

**Policy:**

1. Ship a **curated subset** (on the order of 60–100 marks covering the template integrations and common homelab apps: Home Assistant, Proxmox, AdGuard, Grafana, Uptime Kuma, Nginx Proxy Manager, and frequent neighbours). Do not bundle thousands of icons.
2. Prefer SVG or a single-density vector; if raster, include 2x/3x or a 192px PNG and let Compose scale.
3. Render every logo in a **fixed 40×40dp box** with `ContentScale.Fit` and 12dp rounded container. This is the Heimdall lesson. Never let intrinsic SVG size dictate layout.
4. Map `Service.iconKey` to a bundled asset. Unknown key → monogram.
5. **Monogram fallback:** first letter of the name, Manrope SemiBold, `primary` on `surface_container_highest`, 40dp, 12dp corners. Stable and professional when no mark exists.
6. Icon order is the user's own image, then the bundled selfh.st mark, then a favicon cached from that service, then the Graphite monogram. A user image is a local file. A favicon is saved only from the service's own page: passively when the in-app browser receives `onReceivedIcon`, or when the user taps Fetch icon. That fetch is `GET /favicon.ico` on the service host through the pinned LanGate client, with redirects off, a 256 KB cap, and no public favicon service. SVG is rejected. The decoded image is stored as a PNG of at most 192 px under the app's files directory, which backup excludes. Clear icon deletes that file.
7. Attribution in `About` and `NOTICE`: “Service marks are bundled from selfh.st/icons (CC BY 4.0) and/or dashboard-icons (Apache 2.0). Logos remain the property of their owners and do not imply endorsement.”
8. Publish a trademark-takedown path in the README (email / issue template). That is expected of a public app.

Group icons may be Material Symbols (`dns`, `monitoring`, `lan`, `home`, `desktop_windows` for the template groups Server, Monitoring, Network, Home, Desktop).

---

## 8. Layout: compact vs expanded windows

Follow Android adaptive guidance and the spec, with one recommended deviation on navigation (§18.1).

Use:

- `NavigationSuiteScaffold` for primary destinations.
- `ListDetailPaneScaffold` / `NavigableListDetailPaneScaffold` for Dashboard → service detail / browser, and for Devices → device detail.

Sources: [Build adaptive navigation](https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation), [List-detail](https://developer.android.com/develop/adaptive-apps/guides/list-detail).

### 8.1 Single pane (width < 800 dp or height < 480 dp, any phone, folded cover, or small window)

- Single column, edge-to-edge, 16dp insets.
- `NavigationBar` at the bottom, four destinations, always labeled.
- Tapping a service opens the in-app browser **full screen** (spec).
- Cards: one column, full width. Sparkline sits on the trailing side of the middle row if width ≥ 360dp; otherwise it drops under the meta row (see §10).
- Top bar is small: app name on Dashboard, destination name elsewhere, plus a search action and an edit/reorder action.

### 8.2 Two panes (width ≥ 800 dp and height ≥ 480 dp, any tablet, landscape phone-class window or unfolded inner display)

- `NavigationRail` on the leading edge, labeled, selected indicator uses `primary_container`.
- List pane + detail pane. List pane shows the current destination (Dashboard card grid, Devices, Tools, or Settings). Detail pane shows the open service browser, service detail, tool result, or a placeholder (“Select a service”).
- Dashboard list pane uses a **two-column card grid** only when the *list pane itself* is ≥ 420dp wide. Otherwise one column. This avoids crushed cards when the detail pane is open in a medium window.
- Resizing, rotating, split-screen or unfolding mid-session must keep the open service, scroll position, and the warm WebView. The rail replaces the bar with a cross-fade; do not recompose the WebView.
- Tabletop posture: keep the navigation bar (the `NavigationSuiteScaffold` default). Content stays in the upper half if the pane API supports it; otherwise a simple single column is acceptable.

### 8.3 Search

Add a top-bar search (and a fold-unfold-friendly docked bar when the list pane is wide). Filter services and devices by name or group as the user types. This is Dashy/Homarr’s command-menu idea, scaled to a phone. It is not a fifth tab.

---

## 9. Dashboard anatomy

Top to bottom, in a vertically scrolling column (groups included):

### 9.1 Health header

A `largeIncreased` (20dp) container on `surface_container_low`, padding 16dp, sitting under the top bar.

Layout (folded, stacked if font scale > 1.3):

```
[ 11 / 12 ]     All systems up          [Home]  [2m ago]
[ ■ ■ ■ ■ ■ ■ ■ ■ ■ ■ ■ ■ ]   ← fleet strip
```

- The fraction uses Display Small emphasized, Plex Mono tabular figures are also acceptable here if Display Small in Manrope does not line up — prefer **Plex Mono Medium 22–36sp** for the numbers and a Manrope Title Small “of” if needed. Recommended: one string in Plex Mono, `11 / 12`.
- The verdict line is Title Small / Body Medium: “All systems up”, “1 service down”, “3 slow”, “Away — last known 11 of 12”.
- Home/Away is a chip with icon + word (`home` / `wifi_off`).
- Last check is Label Small + DataSmall relative time (“2m ago”), `on_surface_variant`.
- **Fleet strip (recommended addition):** one 8×20dp rounded pill per service, 3dp gaps, wrapping once then truncating with a “+N” pill. Color and shape follow §4.3 (UP pill, SLOW squircle, DOWN sharp, UNKNOWN dashed). Order is group order, downs do not jump in the strip (they already float inside their group). Tapping a pill scrolls the corresponding card into view. This is Uptime Kuma’s heartbeat, used as a fleet snapshot, and it is the most distinctive LabDeck surface.

When everything is up, the header stays calm: no celebration illustration, no pulsing green. The fleet strip is uniformly the UP color and that is enough.

### 9.2 Quick-action row

Horizontal scrolling row, 8dp below the header. Each action is a 40dp-tall tonal pill (`secondary_container`) with a leading 18dp icon and Label Medium text. Defaults from the spec: Wake PC, Pause AdGuard 10 min, Recheck all. In edit mode the row is reorderable and actions can be added or hidden. Do not use a FAB; it would cover the last card and fight the nav bar.

### 9.3 Groups

Collapsible sections, reorderable by drag **in edit mode only**. Idle mode has no drag handles.

- Header row, 48dp min: group icon (20dp), Title Small name, DataSmall count (`4/4`), trailing chevron that rotates 90°.
- The group’s cards sit in a `largeIncreased` well of `surface_container_low` with 8dp inner padding, or flush on `surface` with only the header — pick **flush + header**, not a double-boxed well, when the cards already have hairlines. A well plus hairline cards is too much chrome. Use a well only behind the health header.
- Down services float to the top of *their* group (spec), with a 2dp `error` outline and no other jump animation beyond a short reorder.
- Empty group: a one-line Body Medium placeholder, “No services yet”, with an “Add” text button.

Template groups and their symbols: Server (`dns`), Monitoring (`monitoring`), Network (`lan`), Home (`home`), Desktop (`desktop_windows`).

---

## 10. Service card specification

Card surface: `surface_container`, shape `large` (16dp), hairline 1dp `outline_variant`. No drop shadow in dark theme. In light theme, also hairline-only — no elevation 1 shadow. Pressed: surface steps up to `surface_container_high` and the hairline goes to `outline`.

Minimum height: 88dp. Equal height within a grid row (Homepage `useEqualHeights`).

### 10.1 Anatomy (folded, width ≥ 360dp)

```
┌─────────────────────────────────────────────┐
│ [icon]  Name                     [ Up  ✓ ]  │
│  40dp   12ms  ·  cert 84d        ▁▂▃▄▂▃▅▄   │
└─────────────────────────────────────────────┘
```

- Leading: 40dp icon box (§7.2).
- Name: one line.
- Status chip: trailing, top. Word + icon, never color alone. Min height 24dp, horizontal padding 8dp, icon 14dp.
- Meta row: DataMedium latency, a middot, cert age. If cert is in the warning or critical window, the cert portion becomes its own chip.
- Sparkline: trailing, 72×28dp, aligned to the meta row.

If compact width is under 360dp, or font scale is ≥ 1.3, stack:

```
[icon]  Name
        12ms  ·  cert 84d
        [ Up  ✓ ]     ▁▂▃▄▂▃▅▄▂▁
```

### 10.2 Unfolded grid card

Same anatomy, slightly tighter padding (12dp) if needed to keep two columns comfortable. Do not hide the sparkline or the status word to “fit more.” If something must give, wrap the meta row.

### 10.3 States

| State | Extra treatment |
| --- | --- |
| UP | Default card |
| SLOW | Status chip in slow shape/color; latency uses slow color |
| DOWN | 2dp error outline; chip in sharp error style; floats to top of group |
| UNKNOWN | Dashed chip; sparkline muted |
| Away (not home, no VPN) | All cards UNKNOWN/Away; header shows Away; no fake downs |
| Muted | Small `notifications_off` 16dp trailing of the name; still shows status |
| Favorite | 16dp star after the name, `primary`, not a loud badge |
| Checking | Chip replaced by a 16dp indeterminate indicator for at most one second, then the last known chip returns with a faint refresh arc |
| Pressed / selected (detail open, unfolded) | Hairline `primary`, container `surface_container_high` |

Long-press (spec): a contextual dropdown or a bottom sheet on compact — “Details”, “Recheck”, “Copy URL”, “Edit”. Use a Material 3 dropdown menu on unfolded, a sheet on folded.

Tap: opens the in-app browser (spec).

---

## 11. Status chips

Composable: `StatusChip(status, latencyMs?)`.

- Content description: `"Status: Up, 12 milliseconds"` / `"Status: Down"` / `"Status: Unknown, not on the home network"`.
- Icons as in §4.3. The icon is leading, the word is trailing. Do not rely on a color dot (Dashy’s default). The chip *is* the indicator.
- Never animate a continuous pulse on DOWN. A single 200ms fade when the state changes is enough. A pulsing red card would be exhausting on a wall-mounted Fold.

---

## 12. Sparklines and charts

### 12.1 Card sparkline (24h latency)

- Size: 72×28dp on folded cards; can grow to 96×28dp on wide grid cards.
- No axes, no labels, no grid.
- 1.5dp stroke, round caps and joins, series color `on_surface_variant`. If the latest sample is SLOW, the line uses `status_slow` foreground; if DOWN, `error`.
- Optional 16% fill under the line.
- Last point is a 3.5dp dot in the series color.
- Down or failed samples are a 2dp error tick on the baseline, not a zero-latency point. Unknown samples leave a gap.
- **Y-scale:** 0 to `max(slowThresholdMs, 95th percentile of the window)`. Outliers are clipped and the last point becomes a 4dp diamond if it was clipped. This keeps a useful shape instead of a flat line under one 8-second timeout.
- Empty history: a single muted dashed baseline.

Draw with Compose `Canvas` / `Path`, not a WebView chart and not a network-loaded JS library.

### 12.2 Service detail: uptime bars and latency chart

Borrow Uptime Kuma’s heartbeat, not Grafana’s dense Grafana-panel chrome.

- **24h and 7d uptime bars:** a row of rounded 4×16dp pills (or bucketed pills for 7d), 2dp gaps, full width. Color/shape follow status tokens. A down bucket is never blended away by neighbours (Kuma’s rule). Tap or long-press a pill for a tooltip: time range, status, latency.
- **Latency chart:** 160dp tall, hairline axes in `outline_variant`, Plex Mono DataSmall labels, threshold dashed line, series `primary` (this is the one place the brand color may represent “our measurements”). Integration “second opinion” from Uptime Kuma, if present, is a thinner `secondary` series or a verdict chip, not a second competing chart.
- Cert panel: a `large` card with lock icon, issuer/subject in Body Medium, dates and fingerprint in Plex Mono, a “Pinned” or “Not pinned” chip, and a “Re-pin” filled tonal button. On mismatch, show old vs new fingerprint in two mono columns and a prominent error container.

---

## 13. Other screens

### 13.1 In-app browser

Slim top bar, `surface_container_high`, 48–56dp:

- Leading: close, then Back / Forward (enabled state only).
- Title: service name, Title Small, one line.
- Cert lock icon, tinted by pin state (`primary` when pinned and matching, `status_slow` when cleartext or about to expire, `error` on mismatch). An http page or integration shows the word Unencrypted. SPEC rule 8: the network security config permits cleartext, and code enforces it. LanGate blocks hosts outside the allowlist. A password or token over http also needs the per-origin opt-in.
- Trailing: reload, desktop-mode toggle, overflow (Open externally, copy URL).

The WebView is the content. No faux-browser brand chrome, no accent-colored address bar. Blocked navigation uses a full-pane message with “Copy link” and “Open in system browser” (confirm first), not a toast.

### 13.2 Devices

Same card language as services, with a trailing action button instead of a sparkline when an action exists. Desktop card:

- Idle: status chip + “Wake” pill.
- Waking: chip replaced by “Waking…” and a determinate 90s bar (checks every 3s, spec).
- Success: “Open Moonlight” primary button.
- Failure: “Retry” tonal button and a one-line error in Body Small.

### 13.3 Tools

A grid of tool launchers (2 columns unfolded, 1–2 folded) using the same 16dp hairline cards, Material Symbol + Title Small + one-line description. The tool itself is a form: outlined text fields, a single primary “Run” button, results in a mono block on `surface_container_low`. Destructive or side-effecting tools (Wake-on-LAN, LAN scan writing a card) confirm first. LAN scan results are a list with status dots *and* words, plus “Add as card”.

### 13.4 Settings

Standard Material 3 settings: grouped section cards, 24dp section gaps, Title Small section labels, one-line Body Large titles and Body Small supporting text. Toggles align trailing. The blocked-requests log is a mono-friendly list (time, host, reason). About contains version, license, icon attribution, and the LAN-only privacy promise.

---

## 14. Widget and Quick Settings tiles

### 14.1 Glance widget

Follow [Android widget style](https://developer.android.com/design/ui/mobile/guides/widgets/style): system corner radius, Material roles, light and dark, optional dynamic surfaces, **fixed status colors**.

Sizes:

| Size | Content |
| --- | --- |
| Small (~2×2) | Health fraction in Plex Mono, verdict word, Home/Away icon. Tapping opens Dashboard. |
| Medium (~4×2, default) | Small content on the leading side; four user-picked services as rows (16dp icon, name, status word+icon, DataSmall latency); a “Wake PC” tonal button. |
| Large (~4×4) | Medium content plus a compact fleet strip and, if space, 24h sparkline for the first two services. |

States: loading skeleton, “Away” (no stale downs presented as live), and “Open LabDeck to finish setup” when unconfigured. Fill the widget grid; do not float a small island of content in a large cell.

### 14.2 Quick Settings tiles

Two tiles, as specified: “Wake PC” and “Pause AdGuard”.

Per [Quick Settings tiles](https://developer.android.com/develop/ui/views/quicksettings-tiles):

- 24dp white (on transparent) vector, function-first, not the app logo.
- Labels ≤ 18 characters: `Wake PC`, `Pause AdGuard`.
- `STATE_ACTIVE` while the PC is up / while AdGuard is paused; `STATE_INACTIVE` otherwise; unavailable when away or unconfigured.
- A tile is not a dashboard. No latency text, no sparkline.

Dynamic shortcuts for favorite services use the service icon (or monogram) and the service name.

---

## 15. Motion

**Default scheme: Material 3 Standard**, not Expressive. LabDeck is an operations surface. Google’s Expressive research found that breaking familiar patterns and over-animating serious tools hurts usability. Springs should ease into place with minimal overshoot.

| Motion | Token / duration | Notes |
| --- | --- | --- |
| Color, opacity, chip change | Effects, fast | 150–200ms fade |
| Card press, chip press | Effects, fast | |
| Group expand/collapse | Spatial, fast | Height + chevron rotation |
| Down-card reorder | Spatial, default | |
| Fold ↔ unfold, pane show/hide | Spatial, default | Do not restart WebView |
| Pull to refresh | Standard indicator | |
| Onboarding page change | Spatial, default | Shared title, fading body |
| First time all-systems-up after a down | Effects, default | One subtle header fade; no confetti |

Honor `AccessibilityManager` / `Reduce motion` (or Compose `LocalAccessibilityManager`): replace spatial moves with fades or instant snaps.

No looping decorative animation, no shimmer on every card while idle, no animated gradient backgrounds.

---

## 16. Empty states, first-run, public onboarding

Do not drop a new user onto a dashboard of `example.lab` cards that immediately go DOWN. That looks like a broken app and it is a poor public first impression. The template stays in the repo as a starting point for the editor, not as live checks.

### 16.1 First-run (4 short steps, one screen each)

Inspired by Homarr’s setup studio, shortened for a phone.

1. **Welcome.** Wordmark, one sentence (“A private dashboard for the services on your LAN.”), three privacy facts with icons: no cloud, no accounts, no data leaves the allowlist. Primary: “Get started”. Text button: “Import a backup”.
2. **Home probe.** Ask for the router / probe host. Explain that LabDeck uses this to know whether you are home, and that it never reads location or Wi-Fi names. Optional VPN CIDR field, collapsed.
3. **Services.** Three choices, visually equal cards: “Add my first service”, “Start from the example template” (opens the editor pre-filled with placeholders, checks still off until the user saves real URLs), “Skip for now”. LAN scan can be offered later from Tools; do not make it step one (permission-light, and the scan is a later build phase).
4. **Preferences.** Dark (default) / Light / System; optional Material You; optional app lock. Primary: “Open dashboard”.

A slim progress indicator (1 of 4 …) sits at the top. The user can leave and resume; an incomplete profile should not run background checks or fire “service down” notifications.

### 16.2 Empty dashboard (configured, zero services)

A quiet illustration (bundled vector, geometric marks — not a cartoon mascot and not a downloaded Lottie), Headline Small “Add your first service”, one sentence, primary button “Add service”, secondary “Import backup”.

### 16.3 Away empty

Not an empty state. The dashboard remains, cards show Away/Unknown, the header explains it, and tools that need the LAN are disabled with a reason.

---

## 17. Accessibility

- Contrast as in §4. Font scale to 200%: cards stack (§10.1), chips wrap, no horizontal clipping of status words.
- Every status has word + icon + shape. Do not add a “color-only” compact mode.
- All images and logos have content descriptions (service name is enough if the name is also on screen; then the logo is decorative and `ignored`).
- Touch targets 48dp.
- TalkBack traversal: header verdict, fleet strip (one node: “12 services, 11 up, 1 down”), quick actions, then groups.
- `statusCheckAccessibility` is not a setting — it is just how chips are built.
- Keyboard / D-pad: useful on unfolded inner screens with a cover keyboard. Focus order follows visual order; search is reachable.
- Do not convey errors only with `error` color in the cert lock; the browser bar also has a text state on mismatch (“Certificate changed”).

---

## 18. Suggested deviations from `SPEC.md`

Each item is a deliberate suggestion, double-checked against platform guidance or a concrete product precedent. None of them relax the hard privacy or networking rules.

### 18.1 Use a navigation rail when unfolded

**Spec:** bottom navigation in all postures.  
**Suggestion:** `NavigationSuiteScaffold` — bar when width or height is compact, or in tabletop; **rail when unfolded**.  
**Why:** This is Android’s canonical adaptive pattern, and nzb360 already does it well on foldables. A bottom bar on the inner display wastes vertical space that the two-column grid needs and is poorer ergonomics on a 7–8" pane.  
**Check:** [Build adaptive navigation](https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation); [nzb360 v20.2 notes](https://www.reddit.com/r/nzb360/comments/1j8vtsk/new_release_v202/).  
**Risk:** Low. Destinations stay the same. Offer a settings toggle “Keep bottom navigation when unfolded” if we want nzb360’s escape hatch; default to the rail.

### 18.2 Do not live-monitor placeholder template services

**Spec:** ship `template.json` with `example.lab` and `192.168.1.x` placeholders.  
**Suggestion:** keep the file, but first-run does not enable checks on placeholders. Importing the template opens the editor. The dashboard stays empty until a real service is saved.  
**Why:** Placeholder HTTP/TCP checks will fail or, worse, poke random `192.168.1.x` addresses on the user’s LAN. Public users will think the app is broken.  
**Check:** Aligns with hard rule 3 (no hardcoded infrastructure as *real* targets) and with Homarr’s staged onboarding.  
**Risk:** Low. Spec still ships the template.

### 18.3 Add a fleet status strip and in-dashboard search

**Spec:** header is “11 of 12 up”, home/away, last check; then quick actions and groups. No search.  
**Suggestion:** add a compact per-service heartbeat strip in the header, and a top-bar search that filters cards.  
**Why:** Uptime Kuma’s bar is the most scannable status pattern in this category; Dashy/Homarr make search first-class once the board grows. Both fit the existing header without adding a destination.  
**Risk:** Low. Purely additive. Hide the strip when there is only one service if it feels redundant.

### 18.4 Hairline tonal cards, not elevation shadows

**Spec:** does not specify card elevation.  
**Suggestion:** Homepage “hairline” + Grafana’s 2026 panel borders. No drop shadows in dark theme.  
**Why:** Shadows on dark surfaces look muddy; hairlines read as more professional and match the tools users already run in the homelab.  
**Risk:** None.

### 18.5 Standard motion, rationed Expressive

**Spec:** “Material 3, dark theme by default with a purple accent and optional Material You.” It does not mandate Expressive motion.  
**Suggestion:** adopt Expressive *type* (emphasized health numbers) and *containment*, but use the **Standard** motion scheme and skip decorative shape morphing.  
**Why:** Google’s research: utilitarian products should stay calmer; overshooting springs on a status board feel wrong and can be motion-sickness prone on a foldable.  
**Check:** [Expressive research](https://design.google/library/expressive-material-design-google-research), [M3 motion schemes](https://m3.material.io/styles/motion/overview/how-it-works).  
**Risk:** None.

### 18.6 Material You must not recolor status

**Spec:** optional Material You.  
**Suggestion:** dynamic color for brand and surfaces only; lock `status_*` and `error*` tokens.  
**Why:** Otherwise “Up” can become unreadable or semantically misleading against a red or green wallpaper. Accessibility requirement “never color alone” is not enough if the colors themselves wander.  
**Risk:** None; this is a tightening of the spec.

### 18.7 Bundle fonts and a curated icon set

**Spec:** no font or CDN downloads; does not name a typeface or icon pack.  
**Suggestion:** bundle Manrope + IBM Plex Mono (both SIL OFL) and a curated selfh.st / dashboard-icons subset, with attribution and a monogram fallback.  
**Why:** Homepage’s plexData pairing is the best data-vs-label treatment in the category; recognizable service marks are a large part of why Heimdall/Dashy/Homepage look “finished”. Runtime fetches are forbidden.  
**Check:** licenses in §7 and §5; Homepage font policy (“both fonts are bundled… no external requests”).  
**Risk:** APK size (keep the set curated). Trademark complaints are possible for any logo pack — mitigate with attribution, a takedown path, and the monogram fallback.

### 18.8 Out of scope for this brief, but already flagged

`InetAddress.isReachable` is unreliable without net-raw permissions on Android, so REACH checks will often fall through to the TCP probe. That is an engine issue, not a visual one, but it makes a first-class UNKNOWN/Away presentation more important than a design afterthought. Certificate pinning in WebView is similarly an engine concern; visually, the lock icon and mismatch panel in §13.1 / §12.2 must be unmistakable.

---

## 19. Implementation notes for Compose

- One `LabDeckTheme` at the root, in the spirit of HA’s `HATheme`. Screens never take raw hex.
- `LabDeckStatusColors` is a separate `CompositionLocal` so Material You can swap the `ColorScheme` without touching status.
- Preview every card and the health header in dark, light, dynamic (if previewable), compact, and medium widths, and at fontScale 1.0 and 1.5.
- Prefer `MaterialTheme.typography` plus two custom `TextStyle`s for data, not ad-hoc `fontSize` in callers.
- Draw sparklines and heartbeat bars with `Canvas`. Keep drawing code free of network types.
- `NavigationSuiteScaffold` + `ListDetailPaneScaffold` should share the same `AppDestinations` enum (Dashboard, Devices, Tools, Settings).
- Widget theme: `GlanceTheme` with a `ColorProvider` that maps the tokens in §4, including the locked status roles.

---

## 20. Sources

- Homepage settings and typography: https://gethomepage.dev/configs/settings/
- Homepage repository: https://github.com/gethomepage/homepage/
- Homarr 2.0: https://homarr.dev/blog/2026/09/03/homarr-2.0/
- Homarr theme presets: https://github.com/homarr-labs/homarr/pull/7468
- Dashy: https://dashy.to/ and https://dashy.to/docs/configuring/
- Dashy repository: https://github.com/lissy93/dashy/
- Heimdall layout/CSS: https://github.com/linuxserver/Heimdall/blob/master/resources/assets/sass/_app.scss
- Heimdall icon boxing: https://github.com/linuxserver/Heimdall/pull/1583
- Glance: https://github.com/glanceapp/glance/
- Glance themes: https://github.com/glanceapp/glance/blob/main/docs/themes.md
- Organizr: https://github.com/causefx/Organizr
- Uptime Kuma: https://github.com/louislam/uptime-kuma
- Uptime Kuma heartbeat bar: https://github.com/louislam/uptime-kuma/blob/master/src/components/HeartbeatBar.vue
- Grafana visual refresh (2026-10-26): https://grafana.com/whats-new/2026-10-26-grafana-visual-ui-refresh/
- Home Assistant Companion Compose system: https://contributors.home-assistant.io/companion/android/compose/
- nzb360: https://nzb360.com/ and https://www.reddit.com/r/nzb360/comments/1j8vtsk/new_release_v202/
- Tailscale Android theming: https://deepwiki.com/tailscale/tailscale-android/3.3-shared-ui-components-and-theming
- PVE Manager (Proxmox Android): https://teahache.github.io/PVE-Manager/
- Material 3 typography: https://m3.material.io/styles/typography
- Material 3 motion: https://m3.material.io/styles/motion/overview/how-it-works
- Material 3 shape: https://m3.material.io/styles/shape
- Material 3 color roles: https://m3.material.io/styles/color/roles
- Expressive research: https://design.google/library/expressive-material-design-google-research
- Compose Material 3: https://developer.android.com/develop/ui/compose/designsystems/material3
- Adaptive navigation: https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation
- List-detail layouts: https://developer.android.com/develop/adaptive-apps/guides/list-detail
- Android widget style: https://developer.android.com/design/ui/mobile/guides/widgets/style
- Quick Settings tiles: https://developer.android.com/develop/ui/views/quicksettings-tiles
- selfh.st/icons: https://github.com/selfhst/icons (CC BY 4.0)
- dashboard-icons license: https://dashboardicons.com/license and https://github.com/homarr-labs/dashboard-icons
- Material Symbols / Material icons license: https://github.com/google/material-design-icons (Apache 2.0)
- Manrope OFL: https://github.com/google/fonts/blob/main/ofl/manrope/OFL.txt
- IBM Plex Mono OFL: https://github.com/google/fonts/blob/main/ofl/ibmplexmono/OFL.txt
