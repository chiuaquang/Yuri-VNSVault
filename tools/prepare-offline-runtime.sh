#!/usr/bin/env bash
# Official llama.cpp Android ARM64 release; no model weights or credentials.
set -euo pipefail
cd "$(dirname "$0")/.."
version=b13368
sha=a0c7515f835dcc79ee53e67d4153fe90c7737539ef4d77ecacbe7ed3233f8c84
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
archive="${1:-$work/llama.tar.gz}"
if [[ $# -eq 0 ]]; then
 curl --fail --location --retry 3 "https://github.com/ggml-org/llama.cpp/releases/download/$version/llama-$version-bin-android-arm64.tar.gz" -o "$archive"
fi
echo "$sha  $archive" | sha256sum -c -
tar -xzf "$archive" -C "$work"
dir="$work/llama-$version"
dest=src/main/lib/arm64-v8a
mkdir -p "$dest"
install -m755 "$dir/llama-server" "$dest/libyuri_llama_server.so"
for lib in libllama-server-impl.so libllama-common.so libllama.so libmtmd.so libggml.so libggml-base.so "$dir"/libggml-cpu-android_*.so; do
  [[ "$lib" == /* ]] || lib="$dir/$lib"
  install -m755 "$lib" "$dest/$(basename "$lib")"
done
# Optional cross-strip reduces installation size; leave dynamic symbols intact.
if [[ -n "${AARCH64_STRIP:-}" ]]; then
 "$AARCH64_STRIP" --strip-debug "$dest/libyuri_llama_server.so" "$dest"/libllama*.so "$dest"/libggml*.so "$dest/libmtmd.so"
fi
mkdir -p src/main/assets/licenses
install -m644 "$dir/LICENSE" src/main/assets/licenses/llama.cpp-MIT.txt
echo "Prepared llama.cpp $version ARM64 (Android 28+)"
