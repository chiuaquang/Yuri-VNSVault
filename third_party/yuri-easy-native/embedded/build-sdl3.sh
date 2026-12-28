#!/usr/bin/env bash
# Build SDL3 from pinned source with a private Java/JNI namespace so SDL2
# (the existing mkxp runtime) and SDL3 can coexist in one Android package.
set -euo pipefail
WORK=$(realpath -m "${1:?work dir}")
SDK=$(realpath "${2:?SDK}")
OUT=$(realpath -m "${3:?Player SDL3 aar output}")
HERE=$(cd "$(dirname "$0")" && pwd)
SDL=4efb4a0d95e8187a77f2574d197e6843e483c5bf
SRC="$WORK/SDL3"
mkdir -p "$SRC"
git -C "$SRC" init -q
git -C "$SRC" remote add origin https://github.com/libsdl-org/SDL.git
git -C "$SRC" sparse-checkout init --cone
# Source/build metadata only; no test audio or music assets.
git -C "$SRC" sparse-checkout set src include cmake android-project build-scripts
git -C "$SRC" fetch --filter=blob:none --depth=1 origin "$SDL"
git -C "$SRC" checkout --detach FETCH_HEAD
test "$(git -C "$SRC" rev-parse HEAD)" = "$SDL"
python3 "$HERE/relocate-sdl.py" "$SRC"
NDK="$SDK/ndk/28.2.13676358"
if [[ ! -f "$NDK/build/cmake/android.toolchain.cmake" ]]; then
  NDK=$(find "$SDK/ndk" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
fi
test -f "$NDK/build/cmake/android.toolchain.cmake"
cmake -S "$SRC" -B "$WORK/sdl-build" -GNinja \
 -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
 -DANDROID_USE_LEGACY_TOOLCHAIN=0 -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=26 \
 -DANDROID_HOME="$SDK" -DSDL_SHARED=ON -DSDL_STATIC=OFF -DSDL_TEST_LIBRARY=OFF \
 -DSDL_TESTS=OFF -DSDL_ANDROID_JAR=ON -DSDL_INSTALL=OFF -DSDL_INSTALL_DOCS=OFF
cmake --build "$WORK/sdl-build" --target SDL3-shared SDL3-jar --parallel 4
test -s "$WORK/sdl-build/libSDL3.so"
test -s "$WORK/sdl-build/SDL3-3.4.22.jar"
# Keep the official 3.4.22 prefab header/ABI metadata. Replace native library
# and Java classes by our same-version source build; discard other ABIs.
curl -fL --retry 2 https://github.com/libsdl-org/SDL/releases/download/release-3.4.22/SDL3-devel-3.4.22-android.zip -o "$WORK/sdl-devel.zip"
python3 "$HERE/repack-sdl.py" "$WORK/sdl-devel.zip" "$WORK/sdl-build/libSDL3.so" "$WORK/sdl-build/SDL3-3.4.22.jar" "$OUT"
readelf -Ws "$WORK/sdl-build/libSDL3.so" > "$WORK/sdl-symbols.txt"
grep -q 'Java_org_yuri_sdl3_SDLActivity_nativeGetVersion' "$WORK/sdl-symbols.txt"
if grep -q 'Java_org_libsdl_app_SDLActivity_nativeGetVersion' "$WORK/sdl-symbols.txt"; then echo "Unexpected stock JNI namespace" >&2; exit 1; fi
echo "SDL3=$SDL (org.yuri.sdl3)" >> "$WORK/source-pins.txt"
