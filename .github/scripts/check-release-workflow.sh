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
# Signing secrets belong in the sign job only. The build job may read the DSN.
python3 - "$release" <<'PY'
import pathlib, sys
text = pathlib.Path(sys.argv[1]).read_text()
build = text.split("  sign:", 1)[0]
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
