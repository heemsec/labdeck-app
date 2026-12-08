#!/usr/bin/env bash
# Fails when the merged release manifest still declares a foreground service.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
manifest="$(find "$root/app/build/intermediates" -path '*release*' -name AndroidManifest.xml | head -n 1)"
if [[ -z "$manifest" ]]; then
  echo "Merged release manifest was not found. Run processReleaseMainManifest first." >&2
  exit 1
fi
if grep -E 'FOREGROUND_SERVICE|foregroundServiceType|SystemForegroundService' "$manifest"; then
  echo "Foreground service leaked into $manifest" >&2
  exit 1
fi
echo "Merged uses-permission entries in $manifest:"
grep -o 'uses-permission android:name="[^"]*"' "$manifest" | sed 's/.*name="//;s/"$//' | sort -u
