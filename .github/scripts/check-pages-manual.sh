#!/usr/bin/env bash
# The public site must stay unpublished until someone starts the Pages workflow by hand.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
workflow="$root/.github/workflows/pages.yml"
if [[ ! -f "$workflow" ]]; then
  echo "pages.yml is missing" >&2
  exit 1
fi
if grep -Eq '^[[:space:]]*(push|pull_request|schedule|release):' "$workflow"; then
  echo "Pages workflow must not run on push, pull request, schedule, or release." >&2
  exit 1
fi
if ! grep -q 'workflow_dispatch:' "$workflow"; then
  echo "Pages workflow must be manual-only." >&2
  exit 1
fi
echo "Pages workflow stays manual-only."
