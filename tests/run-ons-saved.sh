#!/usr/bin/env bash
# Run after JVM OnsScriptTest writes its binary fixture.
set -euo pipefail
cd "$(dirname "$0")/.."
fixture="$(realpath "$1")"; work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
cp -a third_party/onscripter-engine "$work/source"
patch -d "$work/source" -p1 --batch --forward < tools/ons-saved-translation.patch
patch -d "$work/source" -p1 --batch --forward < tools/ons-live-translation.patch
patch -d "$work/source" -p1 --batch --forward < tools/ons-live-hardening.patch
r="$work/source/src/main/cpp/onscripter"
g++ -std=c++11 -w -I "$r" tests/ons-saved-dictionary-test.cpp "$r/ScriptDecoder.cpp" "$r/sjis2utf16.cpp" -o "$work/dictionary"
"$work/dictionary" "$fixture"
mkdir "$work/game"
printf '%s\n' ';mode800' '*define' 'game' '*start' '`Hello there@' '`Second line`' '"Quoted text"' 'select "Yes",*yes,"No",*no' '*yes' 'end' 'Été chaud@' > "$work/game/0.txt"
g++ -std=c++11 -w -include cstdarg -DENABLE_ENGLISH -ffunction-sections -fdata-sections -Wl,--gc-sections -I "$r" tests/ons-script-token-test.cpp "$r/ScriptHandler.cpp" "$r/ScriptDecoder.cpp" "$r/sjis2utf16.cpp" -o "$work/tokens"
"$work/tokens" "$work/game/" "$fixture"
g++ -std=c++11 -w -include cstdarg -DENABLE_ENGLISH -ffunction-sections -fdata-sections -Wl,--gc-sections -I "$r" tests/ons-live-token-test.cpp "$r/ScriptHandler.cpp" "$r/ScriptDecoder.cpp" "$r/sjis2utf16.cpp" -o "$work/live"
"$work/live" "$work/game/" "$fixture"

# Parse the actual generated native patch (no live dictionary) to ensure a
# Latin translation of raw CJK is recognized as text, not a command.
if [ "$#" -ge 2 ]; then
  exported="$(realpath "$2")"
  g++ -std=c++11 -w -include cstdarg -DENABLE_ENGLISH -ffunction-sections -fdata-sections -Wl,--gc-sections -I "$r" tests/ons-native-export-token-test.cpp "$r/ScriptHandler.cpp" "$r/ScriptDecoder.cpp" "$r/sjis2utf16.cpp" -o "$work/native-export"
  "$work/native-export" "$exported/"
fi
