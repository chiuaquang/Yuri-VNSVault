#!/usr/bin/env bash
# Unit regressions for the embedded WOLF core; game assets are never required.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
# The upstream CMake fetch verifies the pinned LZ4 SHA256. To use a local
# already-verified archive, set WOLF_LZ4_ZIP to its absolute path.
if [[ -n "${WOLF_LZ4_ZIP:-}" ]]; then mkdir -p "$out/downloads"; cp "$WOLF_LZ4_ZIP" "$out/downloads/lz4.zip"; fi
cmake -S wolf-runtime/wolf-core -B "$out" -DWOLF_PREVIEW=OFF -DWOLF_PROBE=OFF -DWOLF_TESTS=OFF -DCMAKE_BUILD_TYPE=Release
cmake --build "$out" --parallel "${WOLF_TEST_JOBS:-2}"
${CXX:-c++} -std=c++20 -O2 -I "$root/wolf-runtime/wolf-core/native" "$root/tests/wolf-core-compat-test.cpp" "$out/libwolf_core.a" "$out/libwolf_lz4.a" -o "$out/yuri-wolf-compat-test"
${CXX:-c++} -std=c++20 -O2 -I "$root/wolf-runtime/wolf-core/native" "$root/tests/wolf-autorun-test.cpp" "$out/libwolf_core.a" "$out/libwolf_lz4.a" -o "$out/yuri-wolf-autorun-test"
"$out/yuri-wolf-autorun-test"
"$out/yuri-wolf-compat-test"
${CXX:-c++} -std=c++20 -O2 "$root/wolf-runtime/tests/ArchiveSafetyTest.cpp" -o "$out/yuri-wolf-archive-safety-test"
"$out/yuri-wolf-archive-safety-test"
${CXX:-c++} -std=c++20 -O2 "$root/wolf-runtime/tests/LooseDataSafetyTest.cpp" "$out/libwolf_core.a" "$out/libwolf_lz4.a" -o "$out/yuri-wolf-loose-safety-test"
"$out/yuri-wolf-loose-safety-test"
${CXX:-c++} -std=c++20 -O2 "$root/wolf-runtime/tests/Utf16Utf8Test.cpp" -o "$out/yuri-wolf-unicode-test"
"$out/yuri-wolf-unicode-test"

${CXX:-c++} -std=c++20 -O2 "$root/wolf-runtime/tests/ByteLruTest.cpp" -o "$out/yuri-wolf-lru-test"

${CXX:-c++} -std=c++20 -O2 -I "$root/wolf-runtime/wolf-core/native" "$root/wolf-runtime/tests/OptionalAssetTest.cpp" "$out/libwolf_core.a" "$out/libwolf_lz4.a" -o "$out/yuri-wolf-optional-asset-test"
"$out/yuri-wolf-optional-asset-test"
"$out/yuri-wolf-lru-test"

# Optional local game corpus smoke check on Linux; no copyrighted game data
# is downloaded or committed by this script. Pass an authorized Data folder.
if [[ -n "${WOLF_GAME_DATA:-}" ]]; then
  ${CXX:-c++} -std=c++20 -O2 -I "$root/wolf-runtime/wolf-core/native" "$root/tests/wolf-corpus-audit.cpp" "$out/libwolf_core.a" "$out/libwolf_lz4.a" -o "$out/yuri-wolf-corpus-audit"
  "$out/yuri-wolf-corpus-audit" "$WOLF_GAME_DATA"
fi

# Optional exact user-reported map-11 decision and timeout route. Never
# download or package the fixture in CI; provide the authorized Data folder.
if [[ -n "${WOLF_GATEKEEPER_DATA:-}" ]]; then
  ${CXX:-c++} -std=c++20 -O2 -I "$root/wolf-runtime/wolf-core/native" "$root/tests/wolf-gatekeeper-regression.cpp" "$out/libwolf_core.a" "$out/libwolf_lz4.a" -o "$out/yuri-wolf-gatekeeper-regression"
  "$out/yuri-wolf-gatekeeper-regression" "$WOLF_GATEKEEPER_DATA"
fi
