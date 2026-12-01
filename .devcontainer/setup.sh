#!/usr/bin/env bash
set -euo pipefail

SDK_ROOT="/usr/local/lib/android/sdk"
sudo mkdir -p "${SDK_ROOT}/cmdline-tools"
sudo chown -R "$(whoami)":"$(whoami)" "${SDK_ROOT}"

if [ ! -d "${SDK_ROOT}/cmdline-tools/latest" ]; then
  echo "Installing Android SDK Command-Line Tools..."
  curl -fsSL -L "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" -o /tmp/cmdtools.zip
  unzip -q /tmp/cmdtools.zip -d "${SDK_ROOT}/cmdline-tools"
  mv "${SDK_ROOT}/cmdline-tools/cmdline-tools" "${SDK_ROOT}/cmdline-tools/latest"
  rm -f /tmp/cmdtools.zip
fi

yes | "${SDK_ROOT}/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null 2>&1 || true
"${SDK_ROOT}/cmdline-tools/latest/bin/sdkmanager" \
  "platform-tools" \
  "platforms;android-35" \
  "build-tools;34.0.0" \
  "build-tools;35.0.0"

echo "sdk.dir=${SDK_ROOT}" > android/local.properties
chmod +x android/gradlew

echo "Running MT5 Python Bridge unit tests..."
python3 -m unittest -v android/tests/test_mt5_bridge.py

echo "Codespace ready! Build APK with: cd android && ./gradlew assembleDebug"
