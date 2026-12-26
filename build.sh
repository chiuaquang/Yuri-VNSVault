#!/usr/bin/env bash
if [ -f "$(dirname "$0")/.packed-assets/manifest.json" ]; then python3 "$(dirname "$0")/restore-packed-assets.py" || exit 1; fi
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
if [ -z "${YURI_SIGNING_STORE:-}" ] && [ ! -f build/dev.keystore ]; then
 keytool -genkeypair -noprompt -keystore build/dev.keystore -storepass changeit -keypass changeit -alias lx-dev -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Yuri VNSVault Development'
fi
./gradlew :packageRelease "$@"
echo 'APK: build/outputs/apk/release/YuriVNSVault-release.apk'
