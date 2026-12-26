#!/usr/bin/env bash
if [ -f "$(dirname "$0")/.packed-assets/manifest.json" ]; then python3 "$(dirname "$0")/restore-packed-assets.py" || exit 1; fi
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK r27c or compatible NDK}"
: "${CMAKE:?Set CMAKE to cmake executable}"
: "${NINJA:?Set NINJA to ninja executable}"
"$CMAKE" -G Ninja -S third_party/onscripter-engine -B build/ons-native -DCMAKE_MAKE_PROGRAM="$NINJA" -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release -DANDROID_ARM_NEON=TRUE -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON
"$CMAKE" --build build/ons-native -j 6
mkdir -p src/main/lib/arm64-v8a
cp build/ons-native/libonscripter.so build/ons-native/sdl/libsdl.so src/main/lib/arm64-v8a/
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded src/main/lib/arm64-v8a/*.so
