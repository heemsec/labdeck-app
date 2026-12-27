#!/usr/bin/env bash
# The tag release workflow may read the crash-report address and sign a Play bundle.
# Pull-request CI must not receive those secrets, and the Play bundle must not become a GitHub release asset.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
release="$root/.github/workflows/release.yml"
ci="$root/.github/workflows/ci.yml"
fail=0

if grep -n 'LABDECK_SENTRY_DSN' "$ci"; then
  echo "CI must not read LABDECK_SENTRY_DSN." >&2
  fail=1
fi
if ! grep -q 'secrets.LABDECK_SENTRY_DSN' "$release"; then
  echo "Release workflow must pass LABDECK_SENTRY_DSN from a secret." >&2
  fail=1
fi
if ! grep -q 'bundleRelease' "$release"; then
  echo "Release workflow must build bundleRelease." >&2
  fail=1
fi
if ! grep -q 'jarsigner' "$release"; then
  echo "Release workflow must sign the Play bundle with jarsigner." >&2
  fail=1
fi
if ! grep -q 'name: play-aab' "$release"; then
  echo "Signed Play bundle must be a workflow artifact." >&2
  fail=1
fi
if grep -n 'gh release upload' "$release" | grep -E '\.aab|play-aab'; then
  echo "Play bundle must not be uploaded as a GitHub release asset." >&2
  fail=1
fi
if ! grep -q 'if: always()' "$release"; then
  echo "Decoded keystores must be removed even when signing fails." >&2
  fail=1
fi
if ! grep -q 'verify-release-apk.sh' "$release" || ! grep -q 'verify-play-bundle.sh' "$release"; then
  echo "Release workflow must run the APK and Play bundle verification scripts." >&2
  fail=1
fi
if ! grep -q 'retention-days: 1' "$release"; then
  echo "Unsigned release artifacts must use a short retention period." >&2
  fail=1
fi

python3 - "$release" <<'PY'
import pathlib, sys
text = pathlib.Path(sys.argv[1]).read_text()
build, sign = text.split("  sign:", 1)
if "environment: release-build" not in build:
    print("Build job must use the release-build environment", file=sys.stderr)
    sys.exit(1)
if "environment: release\n" in build or "environment: release\r\n" in build:
    print("Build job must not use the signing environment", file=sys.stderr)
    sys.exit(1)
if "environment: release" not in sign:
    print("Sign job must use the release environment", file=sys.stderr)
    sys.exit(1)
for name in ("KEYSTORE_BASE64", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD",
             "UPLOAD_KEYSTORE_BASE64", "UPLOAD_KEYSTORE_PASSWORD", "UPLOAD_KEY_ALIAS", "UPLOAD_KEY_PASSWORD"):
    if name in build:
        print(f"Build job must not read signing secret {name}", file=sys.stderr)
        sys.exit(1)
print("Signing secrets stay out of the build job.")
PY

if [[ "$fail" -ne 0 ]]; then
  exit 1
fi
echo "Release workflow checks passed."
