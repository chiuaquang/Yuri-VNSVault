#!/usr/bin/env bash
# Build the vendored GPL mkxp-z Android source and matching SDL/Ruby libraries.
# Requires the NDK version pinned by third_party/mkxp-z-android-reworked/deps.json,
# Linux host build tools and Ruby. No Windows runtime or game files.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the pinned Android NDK}"
export ARCH=linux-x86_64
export PATH="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$ARCH/bin:$PATH"
jni="$root/third_party/mkxp-z-android-reworked/app/jni"
# The public repository splits large original assets into verified pieces.
# Restore before xxd generation; the native build requires icon and font files.
if [[ ! -s "$jni/mkxp-z/assets/icon.png" || ! -s "$jni/mkxp-z/assets/liberation.ttf" || ! -s "$jni/mkxp-z/assets/wqymicrohei.ttf" ]]; then
  python3 "$root/restore-packed-assets.py"
fi
for asset in icon.png liberation.ttf wqymicrohei.ttf; do
  test -s "$jni/mkxp-z/assets/$asset"
done
out="${1:-$root/build/rgss-native}"
mkdir -p "$out"
out="$(cd "$out" && pwd)"
cd "$jni"
bash get_deps.sh
make ABI=arm64-v8a
(cd mkxp-z && bash make_xxd.sh)
"$ANDROID_NDK_HOME/ndk-build" NDK_PROJECT_PATH="$jni/.." APP_BUILD_SCRIPT="$jni/Android.mk" NDK_APPLICATION_MK="$jni/Application.mk" APP_ABI=arm64-v8a NDK_OUT="$out/obj" NDK_LIBS_OUT="$out/libs" -j"${YURI_NATIVE_JOBS:-2}"
for so in libmkxp-z.so libSDL2.so libSDL2_image.so libSDL2_ttf.so libSDL2_sound.so libopenal.so libruby.so; do
  file="$out/libs/arm64-v8a/$so"
  test -s "$file"
  llvm-readelf -h "$file" | grep -q 'AArch64'
  llvm-readelf -lW "$file" | awk '/LOAD/ {if($NF!="0x4000" && $NF!="0x10000") bad=1; count++} END {exit(!count || bad)}'
done
llvm-readelf -d "$out/libs/arm64-v8a/libruby.so" | grep -q 'Library soname: \[libruby.so\]'
sha256sum "$out"/libs/arm64-v8a/*.so
