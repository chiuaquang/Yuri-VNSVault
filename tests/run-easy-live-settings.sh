#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ECJ_JAR=${1:?pass ecj jar path}
JSON_JAR=${2:?pass JSON jar path}
# Broker test is compiled with tests/jvm by run-jvm.sh.
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.EasyInGameSessionTest
# Separate classes: this isolated fake ContentResolver/Bundle must not replace
# the main host JVM Android stubs.
mkdir -p build/test-easy-live-settings
harness=third_party/yuri-easy-native/tests/harness
mapfile -t harness_sources < <(find "$harness" -name '*.java' -type f | sort)
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp "$JSON_JAR" \
 -d build/test-easy-live-settings "${harness_sources[@]}" third_party/yuri-easy-native/upstream/YuriLiveBridge.java
timeout 20 java -cp "build/test-easy-live-settings:$JSON_JAR" org.easyrpg.player.player.YuriLiveBridgeTest
timeout 20 java -cp "build/test-easy-live-settings:$JSON_JAR" org.easyrpg.player.player.YuriLiveReconfigureTest
