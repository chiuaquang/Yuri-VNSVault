#!/usr/bin/env bash
# Source preparation and CI build for the Yuri EasyRPG companion. No publishing.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
WORK=$(realpath -m "${1:?work directory, must be new}")
mkdir -p "$WORK"
PLAYER=49822362ff4fa3c9cae17d52625fdd8096e83498
BUILDSCRIPTS=5b0a7bc1e16c5eb3c06ff14c63b6aef9293df3fb
LCF=2df84eb9dc9ce239dc0627763f7e4c92e9a2aabb
pin() {
  local url=$1 commit=$2 dir=$3
  if [[ ! -d "$dir/.git" ]]; then mkdir -p "$dir"; git -C "$dir" init -q; git -C "$dir" remote add origin "$url"; fi
  git -C "$dir" fetch --depth=1 origin "$commit"; git -C "$dir" checkout --detach FETCH_HEAD
  test "$(git -C "$dir" rev-parse HEAD)" = "$commit"
}
pin https://github.com/EasyRPG/Player.git "$PLAYER" "$WORK/Player"
pin https://github.com/EasyRPG/buildscripts.git "$BUILDSCRIPTS" "$WORK/buildscripts"
pin https://github.com/EasyRPG/liblcf.git "$LCF" "$WORK/Player/lib/liblcf"
cd "$WORK/Player"
git apply --check "$HERE/upstream/dialogue.patch"
git apply "$HERE/upstream/dialogue.patch"
git apply --check "$HERE/upstream/save-exit.patch"
git apply "$HERE/upstream/save-exit.patch"
git apply --check "$HERE/rtp/upstream/rtp-graphics.patch"
git apply "$HERE/rtp/upstream/rtp-graphics.patch"
mkdir -p builds/android/app/src/main/assets
bash "$HERE/rtp/fetch-graphics.sh" "$WORK/rtp" "$WORK/Player/builds/android/app/src/main/assets/yuri-rtp-graphics.zip"
python3 "$HERE/rtp/tests/verify.py" "$WORK/Player/builds/android/app/src/main/assets/yuri-rtp-graphics.zip" "$WORK/rtp"
cp "$HERE/upstream/yuri_live_dialogue.h" src/
cp "$HERE/upstream/"*.java builds/android/app/src/main/java/org/easyrpg/player/player/
python3 - <<'PY'
from pathlib import Path
p=Path('builds/android/app/build.gradle')
s=p.read_text().replace("compileSdkVersion 37","compileSdkVersion 36").replace("targetSdkVersion 37","targetSdkVersion 36").replace('applicationId "org.easyrpg.player"','applicationId "yuri.vnsvault.easyrpg"').replace('assetPacks = [":assets"]','// Standalone APK companion, no Play asset delivery')
s=s.replace('signingConfig = signingConfigs.release','signingConfig = null')
p.write_text(s)
p=Path('builds/android/gradle.properties')
s=p.read_text(); import re
s=re.sub(r'^VERSION_CODE=.*$', 'VERSION_CODE=1', s, flags=re.M)
s=re.sub(r'^VERSION_NAME=.*$', 'VERSION_NAME=0.2.54', s, flags=re.M)
s=re.sub(r'^ABI_FILTERS_RELEASE=.*$', 'ABI_FILTERS_RELEASE=arm64-v8a', s, flags=re.M)
p.write_text(s)
p=Path('builds/android/app/src/main/AndroidManifest.xml')
s=p.read_text().replace('<application','<uses-permission android:name="yuri.vnsvault.permission.EASYRPG_BRIDGE"/>\n    <queries><package android:name="yuri.vnsvault.vn"/></queries>\n    <application',1)
s=s.replace('android:allowBackup="true"','android:allowBackup="false"').replace('android:label="@string/app_name"','android:label="Yuri EasyRPG"')
s=s.replace('<!-- Startup Activity -->','<provider android:name=".player.YuriSaveProvider" android:authorities="yuri.vnsvault.easyrpg.saves" android:exported="true" android:readPermission="yuri.vnsvault.permission.EASYRPG_BRIDGE" android:writePermission="yuri.vnsvault.permission.EASYRPG_BRIDGE"/>\n        <!-- Startup Activity -->')
s=s.replace('<!-- Startup Activity -->','<activity android:name=".player.YuriLaunchActivity" android:permission="yuri.vnsvault.permission.EASYRPG_BRIDGE" android:exported="true"/>\n        <!-- Startup Activity -->')
s=s.replace('android:exported="true"\n            android:preferMinimalPostProcessing','android:exported="false"\n            android:preferMinimalPostProcessing')
p.write_text(s)
# Only ARM64 (known flagship user device) in upstream dependency build.
p=Path('../buildscripts/android/2_build_toolchain.sh')
s=p.read_text().splitlines()
p.write_text('\n'.join(line for line in s if not line.startswith('build "ARMeabi-v7a"') and not line.startswith('build "x86"') and not line.startswith('build "x86_64"'))+'\n')
PY
printf 'Player=%s\nbuildscripts=%s\nliblcf=%s\n' "$PLAYER" "$BUILDSCRIPTS" "$LCF" > "$WORK/source-pins.txt"
# Preparation can be tested with no SDK. Building needs Linux, JDK 21,
# autoconf/automake/libtool/pkg-config/meson/ninja/cmake and Android SDK36/NDK28.
if [[ "${BUILD_APK:-0}" != 1 ]]; then echo "Sources prepared; set BUILD_APK=1 for build"; exit 0; fi
export BUILD_LIBLCF=0
export ANDROID_USER_HOME="$WORK/android-user-home"
mkdir -p "$ANDROID_USER_HOME"
cd "$WORK/buildscripts/android"
./1_download_library.sh
yes | ./android-sdk/cmdline-tools/latest/bin/sdkmanager --sdk_root="$PWD/android-sdk" 'platforms;android-36' || test -f android-sdk/platforms/android-36/android.jar
./2_build_toolchain.sh
export ANDROID_HOME="$PWD/android-sdk" ANDROID_SDK_ROOT="$PWD/android-sdk"
export EASYRPG_BUILDSCRIPTS="$WORK/buildscripts"
if [[ "${YURI_EMBEDDED:-0}" == 1 ]]; then
    bash "$HERE/embedded/build-sdl3.sh" "$WORK" "$ANDROID_HOME" "$WORK/Player/builds/android/app/SDL3-3.4.22.aar"
    # Player Java and JNI must use the same namespaced SDL3, without touching SDL2.
    python3 - "$WORK/Player" <<'PYSDL'
from pathlib import Path
import sys
root=Path(sys.argv[1]); files=0
for part in ('src','builds/android/app/src/main/java'):
    for f in (root/part).rglob('*'):
        if f.suffix not in ('.c','.cpp','.h','.hpp','.java') or not f.is_file():continue
        text=f.read_text(encoding='utf-8',errors='surrogateescape')
        new=text.replace('org.libsdl.app','org.yuri.sdl3').replace('org/libsdl/app','org/yuri/sdl3').replace('org_libsdl_app','org_yuri_sdl3')
        if text!=new: f.write_text(new,encoding='utf-8',errors='surrogateescape');files+=1
assert files>=9,files
print('Relocated Player callers:',files)
PYSDL
fi
cd "$WORK/Player/builds/android"
# Build unsigned release APK. The original Yuri signing identity is applied outside CI.
./gradlew --no-daemon :app:assembleRelease -PABI_FILTERS_RELEASE=arm64-v8a -PcmakeOptions=-DPLAYER_BUILD_LIBLCF=ON
APK=app/build/outputs/apk/release/app-release-unsigned.apk
test -s "$APK"
unzip -l "$APK" | grep 'lib/arm64-v8a/libeasyrpg_android.so'
unzip -l "$APK" | grep 'lib/arm64-v8a/libSDL3.so'
unzip -l "$APK" | grep 'assets/yuri-rtp-graphics.zip'
echo "Unsigned release companion at $APK; sign with original Yuri key before distribution."
