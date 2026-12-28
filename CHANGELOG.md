# Changelog

## [Unreleased]

### Added

- Security checkup for saved services: unencrypted HTTP, certificate approval and expiry, and recommended security headers, explained in plain English.
- Sample data can run a labeled simulated checkup with no network access and no writes.
- Diagnose a down or slow service with the existing LAN checks, in order, and a plain-English likely cause.
- Group several services that go down together into one notification, and name a shared host, saved dependency, or Proxmox host only when the app actually knows that relationship.
- Optional Depends on field on a service, pointing at another saved service or device.
- Sample data can open labeled simulated diagnostics with no network access.

### Fixed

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
