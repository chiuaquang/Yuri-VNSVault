#!/bin/bash
# Git sparse partial checkout: never fetch media paths, original RTP, or game content.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
DEST=${1:?new checkout path}
OUT=${2:?output zip path}
PIN=d6b275261ef14a3f93ba2923aaf808235ec77401
test ! -e "$DEST"
# No checkout until explicit path restrictions are installed.
mkdir -p "$DEST"
git -C "$DEST" init -q
git -C "$DEST" remote add origin https://github.com/EasyRPG/RTP.git
git -C "$DEST" config remote.origin.promisor true
git -C "$DEST" config remote.origin.partialclonefilter blob:none
git -C "$DEST" fetch --filter=blob:none --depth 1 origin "$PIN"
test "$(git -C "$DEST" rev-parse FETCH_HEAD)" = "$PIN"
git -C "$DEST" sparse-checkout init --no-cone
{ printf '%s\n' /AUTHORS.md /COPYING /README.md; for d in Backdrop Battle Battle2 BattleCharSet BattleWeapon CharSet ChipSet FaceSet Frame GameOver Monster Panorama Picture System System2 Title; do printf '/%s/*.png\n' "$d"; done; } | git -C "$DEST" sparse-checkout set --no-cone --stdin
git -C "$DEST" checkout --detach "$PIN"
python3 "$HERE/pack-graphics.py" "$DEST" "$OUT"
# Assert no Music/Sound/Movie blob from this commit is locally present, no extra checkout.
tmp=$(mktemp -d);trap 'rm -rf "$tmp"' EXIT
git -C "$DEST" ls-tree -r "$PIN" Music Sound Movie | awk '{print $3}' | sort -u > "$tmp/forbidden"
git -C "$DEST" cat-file --batch-all-objects --batch-check='%(objectname)' 2>/dev/null | sort -u > "$tmp/local"
test -z "$(comm -12 "$tmp/forbidden" "$tmp/local")"
