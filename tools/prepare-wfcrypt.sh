#!/usr/bin/env bash
# Build a dependency-free ARM64 Rijndael-CBC adapter. Only our original C code.
set -euo pipefail
cd "$(dirname "$0")/.."
src="mkxp-runtime/src/main/cpp/wfcrypt/yuri_wfcrypt.c"
dest="src/main/lib/arm64-v8a/libyuri_wfcrypt.so"
mkdir -p "$(dirname "$dest")" build/wfcrypt-native
tmp="build/wfcrypt-native"
if [[ -n "${AARCH64_CC:-}" ]]; then
  : "${AARCH64_AS:?Supply ARM64 assembler}"
  : "${AARCH64_LD:?Supply ARM64 linker}"
  "$AARCH64_CC" -O3 -ffreestanding -fno-builtin -fno-stack-protector -fPIC -fvisibility=hidden -S "$src" -o "$tmp/wfcrypt.s"
  "$AARCH64_AS" -o "$tmp/wfcrypt.o" "$tmp/wfcrypt.s"
  "$AARCH64_LD" -shared --no-undefined -z max-page-size=16384 -z common-page-size=16384 --hash-style=both -soname libyuri_wfcrypt.so -o "$tmp/libyuri_wfcrypt.so" "$tmp/wfcrypt.o"
else
  : "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to Android NDK r27 or compatible, or supply AARCH64_CC/AS/LD}"
  cc="$(find "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt" -path '*/bin/aarch64-linux-android26-clang' -print -quit)"
  [[ -n "$cc" ]] || { echo "Android ARM64 API 26 compiler not found" >&2; exit 1; }
  "$cc" -O3 -ffreestanding -fno-builtin -fno-stack-protector -fPIC -fvisibility=hidden -nostdlib -shared -Wl,--no-undefined,-z,max-page-size=16384,-z,common-page-size=16384,-soname,libyuri_wfcrypt.so "$src" -o "$tmp/libyuri_wfcrypt.so"
fi
cp "$tmp/libyuri_wfcrypt.so" "$dest"
echo "Built $dest"
