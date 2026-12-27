#!/usr/bin/env bash
# A Sentry DSN is a build-time secret. It must not live in a tracked properties file,
# and the Sentry Gradle plugin must stay off.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
fail=0
if [[ -f "$root/gradle.properties" ]] && grep -qi sentry "$root/gradle.properties"; then
  echo "gradle.properties must not mention sentry" >&2
  fail=1
fi
if grep -RIn --include='*.gradle' --include='*.kts' 'io.sentry.android.gradle' "$root" | grep -v '/build/'; then
  echo "The Sentry Gradle plugin is not allowed" >&2
  fail=1
fi
if grep -RIn --include='*.yml' --include='*.yaml' 'LABDECK_SENTRY_DSN' "$root/.github/workflows" | grep -v '/release.yml:'; then
  echo "Only the tag release workflow may read LABDECK_SENTRY_DSN" >&2
  fail=1
fi
if [[ "$fail" -ne 0 ]]; then
  exit 1
fi
echo "No committed Sentry address or Gradle plugin."
