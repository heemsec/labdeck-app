# HomeLab Deck: Google Play Data safety answers (draft)

Draft updated 2026-12-27 to match Phase 8 PR #15 at `f5685ef`, its in-app privacy text (`LegalPages.kt`), and the approved crash reporting settings. Nothing has been entered in Play Console. This replaces `helper/play-notes.md` §2, which said the app collects nothing. That is no longer true for a build that includes a Sentry address, because users can opt in to crash reports.

## Which build this covers

A release build reads the Sentry address from `LABDECK_SENTRY_DSN` or `labdeck.sentryDsn`. If it is empty, the build cannot send crash reports. The answers below assume the Play build **includes** a Sentry address, which is the more cautious case. If the Play build ships without one, the app cannot send anything, and "No data collected" would be accurate. Pick one answer set and keep the privacy policy in step with it.

## Answers

| Question | Answer | Why |
| --- | --- | --- |
| Does your app collect or share any of the required user data types? | **Yes** | Optional crash and ANR reports are sent off the device to Sentry when the user turns them on. |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | Reports go over HTTPS to Sentry's US ingest host. The network security config does not allow plain HTTP to that host. |
| Do you provide a way for users to request that their data be deleted? | **No** | Reports carry no account or identifier that could link them to a person, so a request cannot be matched to specific reports. Turning the switch off or using Erase all data deletes unsent reports and the Sentry installation ID on the phone. Sent reports are removed when Sentry's retention period ends. Answer Yes only if a "last report ID" feature is added and deletion by ID is confirmed to work in Sentry. |
| Account creation | **No accounts** | The app has no sign-in. |

### Data types

| Data type | Collected | Shared | Processed ephemerally | Required or optional | Purpose |
| --- | --- | --- | --- | --- | --- |
| App info and performance: Crash logs | Yes | No | No | Optional (off by default) | App functionality |
| App info and performance: Diagnostics | Yes | No | No | Optional (off by default) | App functionality |
| App info and performance: Other app performance data | No | | | | |
| Location (all) | No | | | | |
| Personal info (all) | No | | | | |
| Financial info, Health and fitness, Messages, Photos and videos, Audio, Files and docs, Calendar, Contacts | No | | | | |
| App activity (all) | No | | | | |
| Web browsing | No | | | | The in-app browser only loads the user's own services. |
| Device or other IDs | No | | | | No user, device, advertising, or installation ID is included in a report. |

"Shared: No" treats Sentry as a service provider that processes reports for the developer. Confirm that Sentry's data processing terms are accepted for the Sentry organization before submitting.

Diagnostics is selected because ANR reports are on. If Play's definition of Diagnostics turns out not to cover ANRs, Crash logs alone still covers them.

### Security practices

| Item | Answer |
| --- | --- |
| Data is encrypted in transit | Yes |
| You can request that data be deleted | No (see above) |
| Independent security review | No |
| Committed to the Families policy | No |

### Other declarations

- Advertising ID: No. The app does not declare or merge `AD_ID`.

## What a crash report contains

From `CrashReporting.kt` and `CrashScrubber.kt` at `f5685ef`:

- Sent only if Settings, Send crash reports is on (off by default), the build has a valid Sentry US address, and the report is from after the user opted in.
- Error type and exception message. The message is kept after scrubbing, or replaced with `[redacted]` if it looks like it contains a URL, IP address, host, email, path, certificate, or secret.
- Stack frames from the app, Android, and common libraries.
- App version and build, Android version.
- Device manufacturer and model only.
- Random report ID and timestamp.
- Not included: hosts, addresses, URLs, service names, tokens, passwords, certificates, screenshots, breadcrumbs, logs, user or device IDs.
- A final check drops the whole report if it still contains something that looks like a URL, IP address, fingerprint, email, long hex string, token, certificate subject, or non-ASCII text.

## Data that stays on the device (not collected)

Service and device lists, check history, certificate pins, imported CAs, integration tokens and passwords, the blocked-request log, settings, WebView cookies for the user's own services, and encrypted export files. These never leave the device unless the user saves an export somewhere themselves.

## Consistency check

The privacy policy draft (`docs-site/privacy.html`) says the same things: crash reports off by default, ANR reports included, manufacturer and model only, messages kept after scrubbing, no identifiers, and deletion only on the device.
