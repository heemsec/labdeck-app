#!/usr/bin/env bash
# Fails when an OkHttp client or WebView is constructed outside the gated factories.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
fail=0
while IFS= read -r file; do
  if grep -nE 'import[[:space:]]+okhttp3\.OkHttpClient[[:space:]]+as[[:space:]]+' "$file"; then
    echo "OkHttp client import alias in $file" >&2
    fail=1
  fi
  if grep -nE '(^|[^A-Za-z0-9_])OkHttpClient\(|(^|[^A-Za-z0-9_])OkHttpClient\.Builder\(' "$file"; then
    echo "Ungated OkHttp client in $file" >&2
    fail=1
  fi
done < <(find "$root/app/src/main" -name '*.kt' ! -path '*/net/LanClient.kt')
while IFS= read -r file; do
  if grep -nE 'import[[:space:]]+android\.webkit\.WebView[[:space:]]+as[[:space:]]+' "$file"; then
    echo "WebView import alias in $file" >&2
    fail=1
  fi
  if grep -nE '(^|[^A-Za-z0-9_])WebView\(' "$file"; then
    echo "WebView constructed outside the browser factory in $file" >&2
    fail=1
  fi
done < <(find "$root/app/src/main" -name '*.kt' ! -path '*/ui/browser/BrowserChrome.kt')
while IFS= read -r file; do
  case "$file" in
    */checks/CheckEngine.kt|*/net/tls/CertProbe.kt|*/widget/WakeTileService.kt) continue ;;
    */tools/ToolSockets.kt)
      if grep -nE 'LanGate|resolve\(|getAllByName' "$file"; then
        echo "ToolSockets must not resolve host names in $file" >&2
        fail=1
      fi
      continue
      ;;
  esac
  if grep -nE '(^|[^A-Za-z0-9_])(Socket|DatagramSocket|HttpURLConnection)\(|\.openConnection\(' "$file"; then
    echo "Ungated socket or URL connection in $file" >&2
    fail=1
  fi
done < <(find "$root/app/src/main" -name '*.kt' -o -name '*.java')
if [[ "$fail" -ne 0 ]]; then
  exit 1
fi
echo "OkHttp clients and WebViews stay in the gated factories."
