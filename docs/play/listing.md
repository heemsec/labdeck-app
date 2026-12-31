# HomeLab Deck: Google Play store listing (draft)

Draft updated 2026-12-27 to match Phase 8 PR #15 at `f5685ef`. Nothing has been entered in Play Console. This replaces the listing draft in `helper/play-notes.md` §5, which used the old LabDeck name and the Pulse-L icon.

## App details

| Field | Value |
| --- | --- |
| App name (max 30 characters) | HomeLab Deck |
| Package name | `io.github.heemsec.homelabdeck` |
| Default language | English (United States), en-US |
| App or game | App |
| Free or paid | Free |
| Category | Tools (alternative: Productivity) |
| Support email | heems.sec@gmail.com |
| Website | https://heemsec.github.io/labdeck-app/ (live only after the site is published at release) |
| Privacy policy URL | https://heemsec.github.io/labdeck-app/privacy.html (same condition) |

## Short description (max 80 characters)

```
Private homelab dashboard. See your LAN services' status at a glance.
```

## Full description (max 4,000 characters)

```
HomeLab Deck is a private dashboard for your homelab. It checks the services on your own network and shows their status on your phone, so you can see what is up, what is slow, and what is down.

There are no accounts and no ads. Checks, the in-app browser, integrations, and tools only reach your local network and VPN ranges you add. Anything else is blocked and listed on the device.

WHAT IT DOES
- Shows services in named groups, with Up, Slow, Down, or Unknown as a word and an icon, plus latency and a small history chart.
- Opens a service's web interface inside the app. Pages that try to leave your allowed network are blocked.
- Uses trust-on-first-use certificate pinning for self-signed or private certificates, and can trust your own local CA.
- Keeps uptime and latency history on the device, and can alert you when a service goes down or comes back.
- Wakes a PC with Wake-on-LAN, directly or through Home Assistant, and opens Moonlight.
- Includes tools for ping, port checks, DNS lookup, HTTP headers, TLS certificates, Wake-on-LAN, and a scan of your current subnet.
- Adds a home-screen widget, Quick Settings tiles, and shortcuts for favorite services.
- Works on phones, tablets, and foldables, with two panes when the window is wide enough.

OPTIONAL INTEGRATIONS
Home Assistant, Proxmox VE, AdGuard Home, Nginx Proxy Manager, Uptime Kuma, and saved Grafana dashboards. A service card also works with just a URL.

PRIVACY AND SECURITY
- No ads. No tracking. Your data stays on this device.
- Tokens and passwords for your services are encrypted on the device. Android backup is off.
- Optional app lock with a biometric or your device PIN. Screenshots are allowed by default. Block screenshots can turn them off, and they stay blocked while a passphrase, token, or password is on screen.
- Export your setup to a file encrypted with a passphrase you choose.
- Crash reports are off by default. If you turn them on, a scrubbed crash or ANR report is sent to Sentry to help fix bugs. Reports do not include your hosts, addresses, or tokens. The privacy policy lists what a report contains.
- Open source under the MIT license.

PERMISSIONS
HomeLab Deck asks for local network access, which Android requires before an app can reach devices on your home network. Without it, checks show as Unknown. Notifications are optional and used only for alerts. Biometrics are optional and used only for the app lock.

REQUIREMENTS
Android 12 or newer. HomeLab Deck is for people who run their own servers or devices at home.

Questions or feedback: heems.sec@gmail.com
```

## Graphics

| Asset | Spec | File | Alt text |
| --- | --- | --- | --- |
| App icon | 512 x 512, 32-bit PNG | `assets/icon-512.png` (rack 1) | Dark rack symbol on a light blue rounded tile. |
| Feature graphic | 1024 x 500, PNG without alpha | `assets/feature-graphic.png` (rack 1, "HomeLab Deck", footer "No ads. No tracking. Your data stays on this device.") | HomeLab Deck name and rack icon on a dark background. |
| Phone screenshots | 2 to 8, PNG or JPEG | [PLACEHOLDER: capture from the first signed release] | [PLACEHOLDER] |
| Foldable screenshots | Optional, 3 to 8 | [PLACEHOLDER: capture from the first signed release] | [PLACEHOLDER] |
| Tablet screenshots | Optional | [PLACEHOLDER] | [PLACEHOLDER] |

Do not upload mock-ups or the site's CSS layout preview as screenshots. Screenshots must not show real hostnames, IP addresses, tokens, or certificates. Use `example.lab` and `192.168.1.x`, or the app's sample data for review (Settings, Sample data for review).

Suggested phone screenshots, once captured:

1. Dashboard with several services, one slow and one down.
2. Service detail with history and the certificate panel.
3. In-app browser showing a service's web UI.
4. Tools tab.
5. Settings, showing the app lock and the crash report switch turned off.

## Notes for Play Console

- The support email is required by Play and appears on the listing. It is also used on the privacy and terms pages.
- Play shows the developer's legal name and country on the listing for a personal account. See `helper/play-notes.md` §7.
- Reviewers have no homelab. Point them to Settings, Sample data for review, in the App access instructions.
- Data safety answers are in `data-safety.md`.
