#!/usr/bin/env bash
set -euo pipefail
godot="$1"
out="$2"
mkdir -p "$out/project" "$out/runtime"
cat > "$out/project/project.godot" <<'EOF'
config_version=4
[application]
config/name="Yuri benign Godot smoke"
run/main_scene="res://main.tscn"
[rendering]
quality/driver/driver_name="GLES2"
EOF
cat > "$out/project/main.tscn" <<'EOF'
[gd_scene load_steps=2 format=2]
[ext_resource type="Script" path="res://main.gd" id=1]
[node name="Main" type="Node"]
script = ExtResource( 1 )
EOF
cat > "$out/project/main.gd" <<'EOF'
extends Node
func _ready():
    var sibling = OS.get_executable_path().get_base_dir().plus_file("addon.pck")
    if not ProjectSettings.load_resource_pack(sibling):
        get_tree().quit(11)
        return
    var f = File.new()
    if f.open("res://hello.txt", File.READ) != OK or f.get_as_text().strip_edges() != "Yuri benign sibling":
        get_tree().quit(12)
        return
    print("YURI_GODOT3_BENIGN_OK")
    get_tree().quit(0)
EOF
printf 'Yuri benign sibling\n' > "$out/project/hello.txt"
cat > "$out/project/make_pack.gd" <<'EOF'
extends SceneTree
func _init():
    var root = OS.get_environment("YURI_TEST_PROJECT")
    var out = OS.get_environment("YURI_TEST_RUNTIME")
    var p = PCKPacker.new()
    if p.pck_start(out.plus_file("sample.pck")) != OK:
        quit(2)
        return
    for name in ["project.godot", "main.gd", "main.tscn"]:
        if p.add_file("res://" + name, root.plus_file(name)) != OK:
            quit(3)
            return
    if p.flush() != OK:
        quit(4)
        return
    p = PCKPacker.new()
    if p.pck_start(out.plus_file("addon.pck")) != OK or p.add_file("res://hello.txt",root.plus_file("hello.txt")) != OK or p.flush()!=OK:
        quit(5)
        return
    quit(0)
EOF
YURI_TEST_PROJECT="$out/project" YURI_TEST_RUNTIME="$out/runtime" "$godot" --path "$out/project" --script "$out/project/make_pack.gd"
cp "$godot" "$out/runtime/sample.x86_64"
chmod +x "$out/runtime/sample.x86_64"
timeout 60 "$out/runtime/sample.x86_64" --path "$out/runtime" --main-pack "$out/runtime/sample.pck" | tee "$out/smoke.log"
grep -Fq YURI_GODOT3_BENIGN_OK "$out/smoke.log"
