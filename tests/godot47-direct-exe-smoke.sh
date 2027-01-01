#!/usr/bin/env bash
set -euo pipefail
godot="$1"
out="$2"
mkdir -p "$out/project" "$out/runtime" "$out/user"
cat > "$out/project/project.godot" <<'EOF'
config_version=5
[application]
config/name="Yuri Direct EXE Synthetic"
run/main_scene="res://main.tscn"
[rendering]
renderer/rendering_method="gl_compatibility"
EOF
cat > "$out/project/main.tscn" <<'EOF'
[gd_scene load_steps=2 format=3]
[ext_resource type="Script" path="res://main.gd" id="1"]
[node name="Main" type="Node"]
script = ExtResource("1")
EOF
cat > "$out/project/main.gd" <<'EOF'
extends Node
func _ready():
    var data = FileAccess.get_file_as_string("res://payload.txt").strip_edges()
    if data != "Synthetic original EXE asset after 2GiB":
        get_tree().quit(11)
        return
    var count=0
    if FileAccess.file_exists("user://mission.dat"):
        var old=FileAccess.open("user://mission.dat",FileAccess.READ)
        if old==null:
            get_tree().quit(12)
            return
        count=old.get_32()
        old.close()
    count+=1
    var f=FileAccess.open("user://mission.dat",FileAccess.WRITE)
    if f==null:
        get_tree().quit(13)
        return
    f.store_32(count)
    f.close()
    print("DIRECT_EXE_FOOTER_ASSET_SAVE_OK count=",count)
    get_tree().quit(0)
EOF
printf 'Synthetic original EXE asset after 2GiB\n' > "$out/project/payload.txt"
cat > "$out/project/make_pack.gd" <<'EOF'
extends SceneTree
func _initialize():
    var args=OS.get_cmdline_user_args()
    var p=PCKPacker.new()
    if p.pck_start(args[1])!=OK:
        quit(2)
        return
    for name in ["project.godot","main.tscn","main.gd","payload.txt"]:
        if p.add_file("res://"+name,args[0].path_join(name))!=OK:
            quit(3)
            return
    quit(0 if p.flush()==OK else 4)
EOF
"$godot" --headless --path "$out/project" --script "$out/project/make_pack.gd" -- "$out/project" "$out/fixture.pck"
# Metadata-only synthetic PE, never executable. PCK sits beyond signed 32-bit boundary.
python3 - "$out/fixture.pck" "$out/runtime/fixture.exe" <<'PY'
import sys,struct,os,shutil
pack,exe=sys.argv[1:]; n=os.path.getsize(pack); start=(1<<31)+4096
head=bytearray(512); head[:2]=b'MZ'; pe=128
struct.pack_into('<I',head,60,pe);head[pe:pe+4]=b'PE\0\0'
struct.pack_into('<HHIIIHH',head,pe+4,0x8664,1,0,0,0,240,0)
struct.pack_into('<H',head,pe+24,0x20b)
section=pe+24+240;head[section:section+8]=b'pck\0\0\0\0\0'
struct.pack_into('<IIII',head,section+8,n+12,0,n+12,start)
with open(exe,'wb') as out,open(pack,'rb') as inp:
    out.write(head);out.seek(start);shutil.copyfileobj(inp,out);out.write(struct.pack('<QI',n,0x43504447))
assert os.path.getsize(exe)==start+n+12
PY
rm "$out/fixture.pck"
exe="$out/runtime/fixture.exe"
# Verify original whole source remains unchanged, and no separate PCK appears.
before=$(sha256sum "$exe")
du -h "$exe"; stat -c 'ORIGINAL_EXE_BYTES=%s ALLOCATED_BLOCKS=%b' "$exe"
for expected in 1 2; do
  XDG_DATA_HOME="$out/user" timeout 60 "$godot" --headless --path "$out/runtime" --main-pack "$exe" | tee "$out/direct-$expected.log"
  grep -Fq "DIRECT_EXE_FOOTER_ASSET_SAVE_OK count=$expected" "$out/direct-$expected.log"
done
test "$before" = "$(sha256sum "$exe")"
test -z "$(find "$out/runtime" -type f -name '*.pck' -print -quit)"
echo DIRECT_ORIGINAL_UNCHANGED_NO_PCK_COPY
