#!/usr/bin/env bash
set -euo pipefail
offline="$PWD/godot-plugin/build/robolectric-deps"
mkdir -p "$offline"
prepare() {
  local version="$1" sha="$2" jar dest
  jar="android-all-instrumented-$version.jar"
  dest="$HOME/.m2/repository/org/robolectric/android-all-instrumented/$version"
  mkdir -p "$dest"
  if ! echo "$sha  $dest/$jar" | sha512sum -c -; then
    curl -fL --retry 2 --connect-timeout 20 --max-time 240 "https://maven-central.storage-download.googleapis.com/maven2/org/robolectric/android-all-instrumented/$version/$jar" -o "$dest/$jar.tmp"
    echo "$sha  $dest/$jar.tmp" | sha512sum -c -
    mv "$dest/$jar.tmp" "$dest/$jar"
  fi
  cp "$dest/$jar" "$offline/$jar"
}
# SDK 34 test runtime + SDK 35 and 36 optional framework-resource resolution by Robolectric 4.16.1.
prepare 14-robolectric-10818077-i7 7cdc0b1306e7865f1acd25a363073149654caee5b8e278c5ae37ff4724185724eff39f0b0111800b521e640bb28698d9d2e655134a801569a0f07470e7b5f455
prepare 15-robolectric-13954326-i7 5fc64ffccf4788154162686b3966ddd63abea8326542c465e2a7f0129fc92770d0e1e8ddcfabd7f1500e491ec02e3b4104b9e51b61fccd9cf08006c9dc02987c
prepare 16-robolectric-13921718-i7 0576318b89abb0a1c9a760a61bb68ccd2d509b33164b8265d6b1fb587a4b7629e1e805b6c7f8fbefab94fc03c8db8100b1d4856a32728803c242d2677aa7ec76
