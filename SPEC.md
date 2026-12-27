# HomeLab Deck spec amendments

The rest of the product spec is unchanged. This file records the rules that later phases changed in the repository.

## §5.5 Crash reporting

Approved by Nick on 2026-12-12. Reporting stays off unless the person turns it on.

1. Traffic to the user's services stays on the LAN and goes through LanGate. The optional crash report is the exception. It is not a LanGate request.
2. The app does not contact anyone outside the LAN except one optional, off-by-default crash and ANR report to Sentry in the US. That report is sent only when the person turns on Settings → Send crash reports and the build was given a Sentry address. A build without that address cannot send anything. The report may contain the error type, a redacted message, app and Android stack frames, versions, and the device model. It does not contain hosts, addresses, URLs, service names, tokens, certificates, or user or device identifiers. No dependency may contact the internet unless this rule says so.
3. The app does not hardcode infrastructure, except CrashEgress, which names Sentry's US ingest domain so the reporter cannot be pointed somewhere else.

## Permissions

The merged release manifest uses `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `ACCESS_LOCAL_NETWORK`, `USE_BIOMETRIC`, and `USE_FINGERPRINT`. AndroidX Biometric merges `USE_FINGERPRINT`. WorkManager merges `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED`.
