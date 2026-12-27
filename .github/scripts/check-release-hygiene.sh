#!/usr/bin/env bash
# Fails when the app asks to install packages, names GitHub as an update host,
# or the merged release permission set drifts from the approved list.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
fail=0

if grep -RIn --include='*.kt' --include='*.xml' --include='*.kts' \
  -e 'REQUEST_INSTALL_PACKAGES' -e 'github.com' -e 'api.github' \
  "$root/app/src/main" | grep -v '/assets/licenses/' | grep -v 'heemsec.github.io/labdeck-app'; then
  echo "App sources mention an installer permission or a GitHub host." >&2
  fail=1
fi

manifest="$root/app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml"
if [[ ! -f "$manifest" ]]; then
  echo "Merged release manifest is missing. Run processReleaseMainManifest first." >&2
  exit 1
fi
if grep -q 'REQUEST_INSTALL_PACKAGES' "$manifest"; then
  echo "Merged manifest requests REQUEST_INSTALL_PACKAGES." >&2
  fail=1
fi

mapfile -t actual < <(grep -oE 'uses-permission[^>]*android:name="[^"]+"' "$manifest" | sed 's/.*android:name="//;s/"$//' | sort -u)
expected=(
  android.permission.ACCESS_LOCAL_NETWORK
  android.permission.ACCESS_NETWORK_STATE
  android.permission.INTERNET
  android.permission.POST_NOTIFICATIONS
  android.permission.RECEIVE_BOOT_COMPLETED
  android.permission.USE_BIOMETRIC
  android.permission.USE_FINGERPRINT
  android.permission.WAKE_LOCK
  io.github.heemsec.homelabdeck.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
)
mapfile -t expected_sorted < <(printf '%s\n' "${expected[@]}" | sort -u)
if [[ "${actual[*]}" != "${expected_sorted[*]}" ]]; then
  echo "Merged permission set drifted." >&2
  printf 'actual:\n%s\n' "${actual[@]}" >&2
  printf 'expected:\n%s\n' "${expected_sorted[@]}" >&2
  fail=1
fi

if [[ "$fail" -ne 0 ]]; then
  exit 1
fi
echo "Release hygiene checks passed."
