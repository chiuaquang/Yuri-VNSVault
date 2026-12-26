#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
python3 tools/prepare-renpy-native.py
mkdir -p build
if [ -z "${YURI_SIGNING_STORE:-}" ] && [ ! -f build/dev.keystore ]; then
 keytool -genkeypair -noprompt -keystore build/dev.keystore -storepass changeit -keypass changeit -alias lx-dev -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Yuri VNSVault Development'
fi
./gradlew :renpy-plugin:packageRelease "$@"
echo 'Plugin: renpy-plugin/build/outputs/apk/release/renpy-plugin-release.apk'
