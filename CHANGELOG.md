# Changelog

## [Unreleased]

### Added

- Display mode for a tablet or phone on a desk or wall: large health banner, clock, last check, outage summary, and a service grid. Open it from Dashboard, Tools, or Settings.
- Display mode can keep the screen awake while plugged in, also on battery, or follow the normal timeout. Night-friendly dark styling, pixel shift, and auto-refresh are optional.
- Sample data can open a labeled sample display with no network access and no writes.
- Optional first-run discovery of common LAN services, with a review step that can add several at once. Find services stays available from Dashboard, Tools, and Settings.
- Optional import of services already listed by a connected Proxmox, Uptime Kuma, or Nginx Proxy Manager.
- Sample data can run a labeled simulated discovery or import with no network access and no writes.
- Security checkup for saved services: unencrypted HTTP, certificate approval and expiry, and recommended security headers, explained in plain English.
- Sample data can run a labeled simulated checkup with no network access and no writes.
- Diagnose a down or slow service with the existing LAN checks, in order, and a plain-English likely cause.
- Group several services that go down together into one notification, and name a shared host, saved dependency, or Proxmox host only when the app actually knows that relationship.
- Optional Depends on field on a service, pointing at another saved service or device.
- Sample data can open labeled simulated diagnostics with no network access.

### Changed

- Screenshots are allowed by default. Block screenshots stays available, and screenshots stay blocked while a passphrase, token, or password is on screen. App lock still hides the recents thumbnail.

### Fixed

- Onboarding local-network and alert permission prompts, Settings alert permission, backup export and import, and the editor image picker no longer crash when the system picker or permission dialog opens.
- Crash-report DSN validation accepts Sentry's 16-digit (up to 20-digit) organization and project IDs.
- A grouped down notification stays until every service in that group has recovered, been muted, or been deleted.
- Flapping alerts stay separate from a grouped down notification.
- An away cycle no longer cancels a grouped down notification while those alerts are still open.

## [1.0.0] - 2026-12-27

### Added

- Tools for ping, port checks, DNS, HTTP headers, TLS inspection, wake, and a subnet scan, all through LanGate.
- App lock, screenshot blocking, encrypted export and import, and the blocked-request log.
- Optional crash reports, off by default.
- Sample data for Play review.

### Changed

- `versionName` is `1.0.0`. `versionCode` is `1000099`, from the release formula.
- Release signing happens in a separate job that reads the `release` environment secrets. The build job has no secrets.
