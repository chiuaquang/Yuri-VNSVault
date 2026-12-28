#!/usr/bin/env bash
# Build ONScripter ARM64 from the verified vendored resources + explicit patch.
# Usage: bash tools/prepare-ons-translation.sh /path/to/android-ndk
set -euo pipefail
cd "$(dirname "$0")/.."
root="$PWD"; ndk="${1:-${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-}}}"
test -f "$ndk/build/cmake/android.toolchain.cmake"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
cp -a third_party/onscripter-engine "$work/source"
patch -d "$work/source" -p1 --batch --forward < tools/ons-saved-translation.patch
patch -d "$work/source" -p1 --batch --forward < tools/ons-live-translation.patch
patch -d "$work/source" -p1 --batch --forward < tools/ons-live-hardening.patch
cmake -S "$work/source" -B "$work/build" -G Ninja \
 -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
 -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static \
 -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
 -DCMAKE_BUILD_TYPE=Release -DCMAKE_CXX_STANDARD=11 \
 -DCMAKE_C_FLAGS="-fcommon -Wno-error=implicit-function-declaration -Wno-error=incompatible-pointer-types"
cmake --build "$work/build" --target onscripter --parallel 4
ons="$work/build/libonscripter.so"; sdl="$work/build/sdl/libsdl.so"
test -s "$ons"; test -s "$sdl"
tools="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
"$tools/llvm-readelf" -h "$ons" | grep 'AArch64'
"$tools/llvm-readelf" --dyn-syms --wide "$ons" | grep 'Java_com_onscripter_ONScripterView_nativeYuriSavedTranslationsVersion'
# Build both linked libs from matching source; leave all RGSS and Ren'Py libs alone.
"$tools/llvm-strip" --strip-unneeded "$ons" "$sdl"
cp "$ons" "$sdl" "$root/src/main/lib/arm64-v8a/"
sha256sum "$root/src/main/lib/arm64-v8a/"{libonscripter,libsdl}.so
