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

# Exact Maven Central artifact, fetched via Google's Central mirror (no alternative binary).
# Verify jar and its original POM before Gradle can resolve either.
testrepo="${YURI_GODOT_TEST_MAVEN:?missing isolated test dependency repository}"
coord="org/robolectric/nativeruntime-dist-compat/1.0.18"
dest="$testrepo/$coord"
mkdir -p "$dest"
verified_test_artifact() {
  local name="$1" sha="$2"
  if ! echo "$sha  $dest/$name" | sha512sum -c -; then
    curl -fL --retry 3 --connect-timeout 20 --max-time 300 "https://maven-central.storage-download.googleapis.com/maven2/$coord/$name" -o "$dest/$name.tmp"
    echo "$sha  $dest/$name.tmp" | sha512sum -c -
    mv "$dest/$name.tmp" "$dest/$name"
  fi
}
verified_test_artifact nativeruntime-dist-compat-1.0.18.jar 1d4122a1c9ea6ad7e5a8ba2d3fc08691fa5d6da9151acfbae93a111c57d2772b65d440e75abee9ed69ebf3b42c42530df1e2e17e7ab48cca2df6c215d4fd4415
verified_test_artifact nativeruntime-dist-compat-1.0.18.pom fe784d6dfb4c860c95c768dcb285522f1cfd29e2b88aabb188b3623ea33525c794551dcdb4b014c22c63848d85f71af967481b762b82ac02d7bb936ee8c5b041
