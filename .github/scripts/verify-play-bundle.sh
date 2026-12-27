#!/usr/bin/env bash
# Confirm the Play bundle has exactly one signer, that signer is the upload key,
# every entry is signed, and the upload certificate differs from the APK signer.
set -euo pipefail

bundle="${1:?signed AAB path}"
keystore="${2:?upload keystore path}"
alias_name="${3:?upload key alias}"
storepass_env="${4:?name of the upload keystore password environment variable}"
apk_cert="${5:?APK signing certificate SHA-256}"
expected_cert="${6:-}"

if [[ ! -f "$bundle" ]]; then
  echo "Signed Play bundle is missing: $bundle" >&2
  exit 1
fi

verify="$(jarsigner -verify -verbose -certs "$bundle" || true)"
printf '%s\n' "$verify" | grep -E 'jar |unsigned|Signer #|Signed by|Warning:|Error:|\?' >&2 || true

if printf '%s\n' "$verify" | grep -qi 'jar is unsigned'; then
  echo "Play bundle is unsigned" >&2
  exit 1
fi
if printf '%s\n' "$verify" | grep -Eqi 'unsigned entr|\? = unsigned entry|^[[:space:]]*\?[[:space:]]'; then
  echo "Play bundle contains unsigned entries" >&2
  exit 1
fi
if printf '%s\n' "$verify" | grep -q 'jar verified, with signer errors'; then
  echo "Play bundle verification reported signer errors" >&2
  exit 1
fi
if ! printf '%s\n' "$verify" | grep -q 'jar verified\.'; then
  echo "Play bundle signature verification failed" >&2
  exit 1
fi

certs="$(keytool -printcert -jarfile "$bundle")"
printf '%s\n' "$certs" >&2
signers="$(printf '%s\n' "$certs" | grep -c '^Signer #' || true)"
if [[ "$signers" != "1" ]]; then
  echo "Expected exactly one Play bundle signer" >&2
  exit 1
fi

bundle_cert="$(
  printf '%s\n' "$certs" | sed -n 's/^[[:space:]]*SHA256: //p' | head -n 1 \
    | tr '[:lower:]' '[:upper:]' | tr -d ':[:space:]'
)"
if [[ -z "$bundle_cert" ]]; then
  echo "Could not read the Play bundle certificate SHA-256" >&2
  exit 1
fi

upload_cert="$(
  keytool -list -v -keystore "$keystore" -storetype PKCS12 -alias "$alias_name" -storepass:env "$storepass_env" \
    | sed -n 's/^[[:space:]]*SHA256: //p' | head -n 1 | tr '[:lower:]' '[:upper:]' | tr -d ':[:space:]'
)"
if [[ -z "$upload_cert" ]]; then
  echo "Could not read the upload keystore certificate SHA-256" >&2
  exit 1
fi
if [[ "$bundle_cert" != "$upload_cert" ]]; then
  echo "Play bundle signer does not match the upload keystore" >&2
  exit 1
fi

apk_cert_norm="$(printf '%s' "$apk_cert" | tr '[:lower:]' '[:upper:]' | tr -d ':[:space:]')"
if [[ -z "$apk_cert_norm" ]]; then
  echo "APK signing certificate SHA-256 is missing" >&2
  exit 1
fi
if [[ "$bundle_cert" == "$apk_cert_norm" ]]; then
  echo "Play bundle must not be signed with the APK app-signing key" >&2
  exit 1
fi

if [[ -n "$expected_cert" ]]; then
  expected="$(printf '%s' "$expected_cert" | tr '[:lower:]' '[:upper:]' | tr -d ':[:space:]')"
  if [[ "$bundle_cert" != "$expected" ]]; then
    echo "Upload certificate SHA-256 does not match EXPECTED_UPLOAD_CERT_SHA256" >&2
    exit 1
  fi
fi

printf '%s\n' "$bundle_cert"
