#!/usr/bin/env bash
# Build only ARM64 native libraries and matching sources for the embedded Yuri runtime.
# No standalone EasyRPG app, APK, package signing or publishing.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
NATIVE=$(dirname "$HERE")
WORK=$(realpath -m "${1:?new work directory}")
ST=$(realpath -m "${2:?staging directory}")
mkdir -p "$WORK" "$ST/player" "$ST/sdl" "$ST/native"
PLAYER=49822362ff4fa3c9cae17d52625fdd8096e83498
BUILDSCRIPTS=5b0a7bc1e16c5eb3c06ff14c63b6aef9293df3fb
LCF=2df84eb9dc9ce239dc0627763f7e4c92e9a2aabb
pin() {
 local url=$1 commit=$2 dir=$3
 mkdir -p "$dir"; git -C "$dir" init -q; git -C "$dir" remote add origin "$url"
 git -C "$dir" fetch --depth=1 origin "$commit"; git -C "$dir" checkout --detach FETCH_HEAD
 test "$(git -C "$dir" rev-parse HEAD)" = "$commit"
}
pin https://github.com/EasyRPG/Player.git "$PLAYER" "$WORK/Player"
pin https://github.com/EasyRPG/buildscripts.git "$BUILDSCRIPTS" "$WORK/buildscripts"
pin https://github.com/EasyRPG/liblcf.git "$LCF" "$WORK/Player/lib/liblcf"
cd "$WORK/Player"
for p in "$NATIVE/upstream/dialogue.patch" "$NATIVE/upstream/save-exit.patch" "$NATIVE/rtp/upstream/rtp-graphics.patch"; do git apply --check "$p"; git apply "$p"; done
mkdir -p builds/android/app/src/main/assets
bash "$NATIVE/rtp/fetch-graphics.sh" "$WORK/rtp" "$WORK/Player/builds/android/app/src/main/assets/yuri-rtp-graphics.zip"
python3 "$NATIVE/rtp/tests/verify.py" "$WORK/Player/builds/android/app/src/main/assets/yuri-rtp-graphics.zip" "$WORK/rtp"
cp "$NATIVE/upstream/yuri_live_dialogue.h" src/
cp "$NATIVE/upstream/"*.java builds/android/app/src/main/java/org/easyrpg/player/player/
python3 - <<'PY'
from pathlib import Path
import re
# Configure native CMake via AGP's externalNativeBuild task. Never assemble an APK.
p=Path('builds/android/app/build.gradle')
s=p.read_text().replace("compileSdkVersion 37","compileSdkVersion 36").replace("targetSdkVersion 37","targetSdkVersion 36")
s=s.replace('assetPacks = [":assets"]','// Embedded native build only; no asset-pack distribution.')
s=s.replace('signingConfig = signingConfigs.release','signingConfig = null')
p.write_text(s)
p=Path('builds/android/gradle.properties');s=p.read_text()
s=re.sub(r'^ABI_FILTERS_RELEASE=.*$', 'ABI_FILTERS_RELEASE=arm64-v8a', s, flags=re.M);p.write_text(s)
p=Path('../buildscripts/android/2_build_toolchain.sh')
s=p.read_text().splitlines()
p.write_text('\n'.join(line for line in s if not line.startswith('build "ARMeabi-v7a"') and not line.startswith('build "x86"') and not line.startswith('build "x86_64"'))+'\n')
PY
printf 'Player=%s\nbuildscripts=%s\nliblcf=%s\n' "$PLAYER" "$BUILDSCRIPTS" "$LCF" > "$WORK/source-pins.txt"
export BUILD_LIBLCF=0
export ANDROID_USER_HOME="$WORK/android-user-home"
mkdir -p "$ANDROID_USER_HOME"
cd "$WORK/buildscripts/android"
./1_download_library.sh
yes | ./android-sdk/cmdline-tools/latest/bin/sdkmanager --sdk_root="$PWD/android-sdk" 'platforms;android-36' || test -f android-sdk/platforms/android-36/android.jar
./2_build_toolchain.sh
export ANDROID_HOME="$PWD/android-sdk" ANDROID_SDK_ROOT="$PWD/android-sdk"
export EASYRPG_BUILDSCRIPTS="$WORK/buildscripts"
bash "$HERE/build-sdl3.sh" "$WORK" "$ANDROID_HOME" "$WORK/Player/builds/android/app/SDL3-3.4.22.aar"
python3 - "$WORK/Player" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1]);files=0
for part in ('src','builds/android/app/src/main/java'):
 for f in (root/part).rglob('*'):
  if f.suffix not in ('.c','.cpp','.h','.hpp','.java') or not f.is_file():continue
  text=f.read_text(encoding='utf-8',errors='surrogateescape')
  new=text.replace('org.libsdl.app','org.yuri.sdl3').replace('org/libsdl/app','org/yuri/sdl3').replace('org_libsdl_app','org_yuri_sdl3')
  if text!=new: f.write_text(new,encoding='utf-8',errors='surrogateescape');files+=1
assert files>=9,files
print('Relocated native callers:',files)
PY
cd "$WORK/Player/builds/android"
./gradlew --no-daemon :app:externalNativeBuildRelease -PABI_FILTERS_RELEASE=arm64-v8a -PcmakeOptions=-DPLAYER_BUILD_LIBLCF=ON
test ! -d app/build/outputs/apk || test -z "$(find app/build/outputs/apk -name '*.apk' -print -quit)"
cp "$WORK/sdl-build/libSDL3.so" "$ST/native/"
for name in libeasyrpg_android.so libgamebrowser.so; do
 source=$(find app/build app/.cxx -type f -path "*/arm64-v8a/$name" -print 2>/dev/null | head -1 || true)
 test -n "$source"; test -s "$source"; cp "$source" "$ST/native/$name"
 readelf -h "$ST/native/$name" | grep AArch64
done
cp -a app/src/main/java app/src/main/res app/src/main/AndroidManifest.xml "$ST/player"
cp -a app/src/main/assets/yuri-rtp-graphics.zip "$ST"
cp -a "$WORK/SDL3/android-project/app/src/main/java/org/libsdl/app/"*.java "$ST/sdl"
cp "$WORK/source-pins.txt" "$ST"
(cd "$ST" && sha256sum native/*.so yuri-rtp-graphics.zip > SHA256SUMS)
echo "Embedded libraries and source staged. No APK produced."
