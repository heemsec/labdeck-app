#!/usr/bin/env bash
# Accept a correctly signed release APK. apksigner 36 signs a minSdk 31 APK with
# v3 even when v2 is requested, so v2 or v3 is enough. Reject unsigned, tampered,
# wrong-key, and v1-only APKs.
set -euo pipefail

apk="${1:?signed APK path}"
apksigner="${2:?apksigner path}"
keystore="${3:?release keystore path}"
alias_name="${4:?release key alias}"
storepass_env="${5:?name of the keystore password environment variable}"
expected_cert="${6:-}"

if [[ ! -f "$apk" ]]; then
  echo "Signed APK is missing: $apk" >&2
  exit 1
fi
if [[ ! -x "$apksigner" ]]; then
  echo "apksigner is missing: $apksigner" >&2
  exit 1
fi

if ! verify="$("$apksigner" verify --verbose --print-certs "$apk")"; then
  echo "APK signature verification failed" >&2
  exit 1
fi
printf '%s\n' "$verify" >&2

if ! printf '%s\n' "$verify" | grep -q '^Verifies$'; then
  echo "APK did not verify" >&2
  exit 1
fi
if printf '%s\n' "$verify" | grep -q 'Verified using v1 scheme (JAR signing): true'; then
  echo "v1-only or v1-signed APKs are not accepted" >&2
  exit 1
fi
v2="$(printf '%s\n' "$verify" | sed -n 's/^Verified using v2 scheme (APK Signature Scheme v2): //p')"
v3="$(printf '%s\n' "$verify" | sed -n 's/^Verified using v3 scheme (APK Signature Scheme v3): //p')"
if [[ "$v2" != "true" && "$v3" != "true" ]]; then
  echo "APK must verify with signature scheme v2 or v3" >&2
  exit 1
fi
if printf '%s\n' "$verify" | grep -q 'Verified using v4 scheme (APK Signature Scheme v4): true'; then
  echo "v4 signatures are not used for this release" >&2
  exit 1
fi

signers="$(printf '%s\n' "$verify" | sed -n 's/^Number of signers: //p')"
if [[ "$signers" != "1" ]] || printf '%s\n' "$verify" | grep -q 'Signer #2 '; then
  echo "Expected exactly one APK signer" >&2
  exit 1
fi

cert="$(printf '%s\n' "$verify" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | tr '[:lower:]' '[:upper:]' | tr -d ':')"
if [[ -z "$cert" ]]; then
  echo "Could not read the APK signing certificate SHA-256" >&2
  exit 1
fi

keystore_cert="$(
  keytool -list -v -keystore "$keystore" -storetype PKCS12 -alias "$alias_name" -storepass:env "$storepass_env" \
    | sed -n 's/^[[:space:]]*SHA256: //p' | head -n 1 | tr '[:lower:]' '[:upper:]' | tr -d ':[:space:]'
)"
if [[ -z "$keystore_cert" ]]; then
  echo "Could not read the release keystore certificate SHA-256" >&2
  exit 1
fi
if [[ "$cert" != "$keystore_cert" ]]; then
  echo "APK signer does not match the release keystore" >&2
  exit 1
fi

if [[ -n "$expected_cert" ]]; then
  expected="$(printf '%s' "$expected_cert" | tr '[:lower:]' '[:upper:]' | tr -d ':[:space:]')"
  if [[ "$cert" != "$expected" ]]; then
    echo "Signing certificate SHA-256 does not match EXPECTED_CERT_SHA256" >&2
    exit 1
  fi
fi

printf '%s\n' "$cert"
