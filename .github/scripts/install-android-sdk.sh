#!/usr/bin/env bash
# Installs the Android command-line tools and the SDK packages this repo compiles against.
# Uses ANDROID_HOME when it is set, otherwise $HOME/android-sdk.
set -euo pipefail

SDK_ROOT="${ANDROID_HOME:-$HOME/android-sdk}"
CMDLINE_REV="15859902"
CMDLINE_URL="https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_REV}_latest.zip"
# SHA-256 of commandlinetools-linux-15859902_latest.zip from dl.google.com.
CMDLINE_SHA256="4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583"

mkdir -p "${SDK_ROOT}/cmdline-tools"
if [[ ! -x "${SDK_ROOT}/cmdline-tools/latest/bin/sdkmanager" ]]; then
  tmp="$(mktemp -d)"
  curl -fsSL -o "${tmp}/cmdtools.zip" "${CMDLINE_URL}"
  echo "${CMDLINE_SHA256}  ${tmp}/cmdtools.zip" | sha256sum -c -
  unzip -q "${tmp}/cmdtools.zip" -d "${tmp}"
  rm -rf "${SDK_ROOT}/cmdline-tools/latest"
  mv "${tmp}/cmdline-tools" "${SDK_ROOT}/cmdline-tools/latest"
  rm -rf "${tmp}"
fi

export ANDROID_HOME="${SDK_ROOT}"
SDKMANAGER="${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager"

set +o pipefail
yes | "${SDKMANAGER}" --sdk_root="${ANDROID_HOME}" --licenses >/dev/null || true
set -o pipefail

"${SDKMANAGER}" --sdk_root="${ANDROID_HOME}" --install \
  "platforms;android-37.2" \
  "build-tools;36.0.0" \
  "platform-tools"

if [[ -n "${GITHUB_ENV:-}" ]]; then
  echo "ANDROID_HOME=${ANDROID_HOME}" >> "${GITHUB_ENV}"
fi

echo "Android SDK ready at ${ANDROID_HOME}"
