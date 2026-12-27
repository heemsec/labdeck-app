#!/usr/bin/env bash
# Sign the unsigned release APK and AAB with disposable keys and check the
# success path plus the rejection cases the release workflow must catch.
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
apksigner="${APKSIGNER:-${ANDROID_HOME:-$HOME/android-sdk}/build-tools/36.0.0/apksigner}"
unsigned_apk="${UNSIGNED_APK:-$root/app/build/outputs/apk/release/homelabdeck-release-unsigned.apk}"
unsigned_aab="${UNSIGNED_AAB:-$root/app/build/outputs/bundle/release/homelabdeck-release.aab}"
verify_apk="$root/.github/scripts/verify-release-apk.sh"
verify_aab="$root/.github/scripts/verify-play-bundle.sh"

if [[ ! -x "$apksigner" ]]; then
  echo "apksigner 36.0.0 is required" >&2
  exit 1
fi
if [[ ! -f "$unsigned_apk" || ! -f "$unsigned_aab" ]]; then
  echo "Build assembleRelease and bundleRelease before this signing test" >&2
  exit 1
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
pass=0
fail=0

expect_ok() {
  local name="$1"
  shift
  if "$@"; then
    echo "PASS $name"
    pass=$((pass + 1))
  else
    echo "FAIL $name (expected success)" >&2
    fail=$((fail + 1))
  fi
}

expect_fail() {
  local name="$1"
  shift
  if "$@"; then
    echo "FAIL $name (expected failure)" >&2
    fail=$((fail + 1))
  else
    echo "PASS $name"
    pass=$((pass + 1))
  fi
}

keytool -genkeypair -keystore "$work/release.p12" -storetype PKCS12 -alias labdeck \
  -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Throwaway Release" \
  -storepass changeit -keypass changeit >/dev/null
keytool -genkeypair -keystore "$work/upload.p12" -storetype PKCS12 -alias upload \
  -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Throwaway Upload" \
  -storepass changeit -keypass changeit >/dev/null
keytool -genkeypair -keystore "$work/other.p12" -storetype PKCS12 -alias other \
  -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Throwaway Other" \
  -storepass changeit -keypass changeit >/dev/null

export KEYSTORE_PASSWORD=changeit
export UPLOAD_KEYSTORE_PASSWORD=changeit

"$apksigner" sign \
  --ks "$work/release.p12" \
  --ks-key-alias labdeck \
  --ks-pass env:KEYSTORE_PASSWORD \
  --key-pass env:KEYSTORE_PASSWORD \
  --v1-signing-enabled false \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --v4-signing-enabled false \
  --out "$work/good.apk" \
  "$unsigned_apk"

apk_cert="$("$verify_apk" "$work/good.apk" "$apksigner" "$work/release.p12" labdeck KEYSTORE_PASSWORD)"
expect_ok "signed APK verifies with the release key" \
  "$verify_apk" "$work/good.apk" "$apksigner" "$work/release.p12" labdeck KEYSTORE_PASSWORD "$apk_cert"

expect_fail "unsigned APK is rejected" \
  "$verify_apk" "$unsigned_apk" "$apksigner" "$work/release.p12" labdeck KEYSTORE_PASSWORD

cp "$work/good.apk" "$work/tampered.apk"
printf 'x' | dd of="$work/tampered.apk" bs=1 seek=128 conv=notrunc status=none
expect_fail "tampered APK is rejected" \
  "$verify_apk" "$work/tampered.apk" "$apksigner" "$work/release.p12" labdeck KEYSTORE_PASSWORD

"$apksigner" sign \
  --ks "$work/other.p12" \
  --ks-key-alias other \
  --ks-pass env:KEYSTORE_PASSWORD \
  --key-pass env:KEYSTORE_PASSWORD \
  --v1-signing-enabled false \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --v4-signing-enabled false \
  --out "$work/wrong-key.apk" \
  "$unsigned_apk"
expect_fail "APK signed with the wrong key is rejected" \
  "$verify_apk" "$work/wrong-key.apk" "$apksigner" "$work/release.p12" labdeck KEYSTORE_PASSWORD

"$apksigner" sign \
  --ks "$work/release.p12" \
  --ks-key-alias labdeck \
  --ks-pass env:KEYSTORE_PASSWORD \
  --key-pass env:KEYSTORE_PASSWORD \
  --v1-signing-enabled true \
  --v2-signing-enabled false \
  --v3-signing-enabled false \
  --v4-signing-enabled false \
  --out "$work/v1-only.apk" \
  "$unsigned_apk" || true
expect_fail "v1-only APK is rejected" \
  "$verify_apk" "$work/v1-only.apk" "$apksigner" "$work/release.p12" labdeck KEYSTORE_PASSWORD

expect_fail "APK expected-certificate mismatch is rejected" \
  "$verify_apk" "$work/good.apk" "$apksigner" "$work/release.p12" labdeck KEYSTORE_PASSWORD \
  "0000000000000000000000000000000000000000000000000000000000000000"

cp "$unsigned_aab" "$work/good.aab"
jarsigner -keystore "$work/upload.p12" -storetype PKCS12 \
  -storepass:env UPLOAD_KEYSTORE_PASSWORD \
  -keypass:env UPLOAD_KEYSTORE_PASSWORD \
  -sigalg SHA256withRSA -digestalg SHA-256 \
  "$work/good.aab" upload >/dev/null
upload_cert="$("$verify_aab" "$work/good.aab" "$work/upload.p12" upload UPLOAD_KEYSTORE_PASSWORD "$apk_cert")"
expect_ok "signed Play bundle verifies with the upload key" \
  "$verify_aab" "$work/good.aab" "$work/upload.p12" upload UPLOAD_KEYSTORE_PASSWORD "$apk_cert" "$upload_cert"

expect_fail "unsigned Play bundle is rejected" \
  "$verify_aab" "$unsigned_aab" "$work/upload.p12" upload UPLOAD_KEYSTORE_PASSWORD "$apk_cert"

cp "$work/good.aab" "$work/unsigned-entry.aab"
printf 'unsigned\n' > "$work/unsigned.txt"
(cd "$work" && jar uf unsigned-entry.aab unsigned.txt)
jar tf "$work/unsigned-entry.aab" | grep -qx 'unsigned.txt'
expect_fail "Play bundle with an unsigned entry is rejected" \
  "$verify_aab" "$work/unsigned-entry.aab" "$work/upload.p12" upload UPLOAD_KEYSTORE_PASSWORD "$apk_cert"

cp "$unsigned_aab" "$work/app-key.aab"
jarsigner -keystore "$work/release.p12" -storetype PKCS12 \
  -storepass:env KEYSTORE_PASSWORD \
  -keypass:env KEYSTORE_PASSWORD \
  -sigalg SHA256withRSA -digestalg SHA-256 \
  "$work/app-key.aab" labdeck >/dev/null
expect_fail "Play bundle signed with the app-signing key is rejected" \
  "$verify_aab" "$work/app-key.aab" "$work/upload.p12" upload UPLOAD_KEYSTORE_PASSWORD "$apk_cert"

cp "$unsigned_aab" "$work/wrong-upload.aab"
jarsigner -keystore "$work/other.p12" -storetype PKCS12 \
  -storepass:env UPLOAD_KEYSTORE_PASSWORD \
  -keypass:env UPLOAD_KEYSTORE_PASSWORD \
  -sigalg SHA256withRSA -digestalg SHA-256 \
  "$work/wrong-upload.aab" other >/dev/null
expect_fail "Play bundle signed with the wrong upload key is rejected" \
  "$verify_aab" "$work/wrong-upload.aab" "$work/upload.p12" upload UPLOAD_KEYSTORE_PASSWORD "$apk_cert"

expect_fail "Play bundle expected-certificate mismatch is rejected" \
  "$verify_aab" "$work/good.aab" "$work/upload.p12" upload UPLOAD_KEYSTORE_PASSWORD "$apk_cert" \
  "0000000000000000000000000000000000000000000000000000000000000000"

echo "Signing checks: ${pass} passed, ${fail} failed"
if [[ "$fail" -ne 0 ]]; then
  exit 1
fi
