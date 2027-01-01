#!/usr/bin/env bash
set -euo pipefail
# Authorized Spine integration: fetch exact official sources, never vendor or include any game.
godot="$(realpath "$1")"
notices="$(realpath -m "$2")"
src="$(realpath -m "$3")"
pin=a58210a5f2e4230ddf3a4286b3161d23ba773af0
test "$(git -C "$godot" rev-parse HEAD)" = ed1daf0bf001b61586d9930840f2f1394092c079
test ! -e "$src"
git init -q "$src"
git -C "$src" remote add origin https://github.com/EsotericSoftware/spine-runtimes.git
git -C "$src" config remote.origin.promisor true
git -C "$src" config remote.origin.partialclonefilter blob:none
git -C "$src" sparse-checkout init --cone
git -C "$src" sparse-checkout set spine-godot/spine_godot spine-cpp examples/spineboy/export
git -C "$src" fetch --depth 1 --filter=blob:none origin "$pin"
git -C "$src" checkout -q --detach FETCH_HEAD
test "$(git -C "$src" rev-parse HEAD)" = "$pin"
grep -F '#define SPINE_VERSION_STRING "4.3"' "$src/spine-cpp/include/spine/Version.h"
for class in SpineAtlasResource SpineSkeletonFileResource SpineSkeletonDataResource SpineSprite; do
  grep -F "GDREGISTER_CLASS($class)" "$src/spine-godot/spine_godot/register_types.cpp"
done
# Upstream setup.sh uses this sibling layout; SCsub includes #../spine_godot/spine-cpp/include.
module="$(dirname "$godot")/spine_godot"
test ! -e "$module"
cp -R "$src/spine-godot/spine_godot" "$module"
test ! -e "$module/spine-cpp"
cp -R "$src/spine-cpp" "$module/spine-cpp"
test -f "$module/SCsub" && test -f "$module/config.py"
mkdir -p "$notices"
cp "$src/LICENSE" "$notices/SPINE-RUNTIMES-LICENSE.txt"
cp "$src/spine-cpp/LICENSE" "$notices/SPINE-CPP-LICENSE.txt"
cat > "$notices/SPINE-NOTICE.txt" <<'NOTICE'
Spine Runtimes copyright (c) 2013-2026 Esoteric Software LLC.
Official spine-godot + spine-cpp 4.3, exact source a58210a5f2e4230ddf3a4286b3161d23ba773af0.
https://github.com/EsotericSoftware/spine-runtimes
Included root Spine Runtimes License and component spine-cpp license verbatim.
Spine runtime is separately licensed, not relicensed under Godot MIT or Yuri GPL.
Integration/distribution requires compliance with the Spine Editor License
Agreement section 2 and runtime license; downstream modifiers/developers
must have their own applicable Spine Editor license as required by those terms.
https://esotericsoftware.com/spine-editor-license
This is a player runtime, not an editor or rigging/keyframing tool.
No game content, Spine Editor activation key, or Spine Editor binary included.
NOTICE
echo "Pinned official Spine module 4.3 prepared for Godot 4.7.2 (separately licensed)"
