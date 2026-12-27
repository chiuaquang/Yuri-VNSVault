#!/usr/bin/env bash
if [ -f "$(dirname "$0")/.packed-assets/manifest.json" ]; then python3 "$(dirname "$0")/restore-packed-assets.py" || exit 1; fi
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
python3 tools/prepare-game-cab.py
if [ ! -f src/main/lib/arm64-v8a/libyuri_wfcrypt.so ]; then bash tools/prepare-wfcrypt.sh; fi
if [ ! -x src/main/lib/arm64-v8a/libyuri_llama_server.so ]; then bash tools/prepare-offline-runtime.sh; fi
if [ ! -x src/main/lib/arm64-v8a/libyrtp_inno.so ]; then
 if ! command -v patchelf >/dev/null; then echo "RTP reader: install patchelf then run python3 tools/prepare-rtp-inno.py" >&2; exit 1; fi
 python3 tools/prepare-rtp-inno.py
fi
if [ -z "${YURI_SIGNING_STORE:-}" ] && [ ! -f build/dev.keystore ]; then
 keytool -genkeypair -noprompt -keystore build/dev.keystore -storepass changeit -keypass changeit -alias lx-dev -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Yuri VNSVault Development'
fi
./gradlew :packageRelease "$@"
echo 'APK: build/outputs/apk/release/YuriVNSVault-release.apk'
