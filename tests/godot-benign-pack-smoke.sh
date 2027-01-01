#!/usr/bin/env bash
set -euo pipefail
godot="$1"
out="$2"
mkdir -p "$out/project" "$out/runtime"
cat > "$out/project/project.godot" <<'EOF'
config_version=5
[application]
config/name="Yuri benign Godot smoke"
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
    var sibling = OS.get_executable_path().get_base_dir().path_join("addon.pck")
    if not ProjectSettings.load_resource_pack(sibling):
        get_tree().quit(11)
        return
    if FileAccess.get_file_as_string("res://hello.txt").strip_edges() != "Yuri benign sibling":
        get_tree().quit(12)
        return
    print("YURI_GODOT_BENIGN_OK")
    get_tree().quit(0)
EOF
printf 'Yuri benign sibling\n' > "$out/project/hello.txt"
cat > "$out/project/make_pack.gd" <<'EOF'
extends SceneTree
func _initialize():
    var args = OS.get_cmdline_user_args()
    var root = args[0]
    var out = args[1]
    var p = PCKPacker.new()
    if p.pck_start(out.path_join("sample.pck")) != OK:
        quit(2)
        return
    for name in ["project.godot", "main.gd", "main.tscn"]:
        if p.add_file("res://" + name, root.path_join(name)) != OK:
            quit(3)
            return
    if p.flush() != OK:
        quit(4)
        return
    p = PCKPacker.new()
    if p.pck_start(out.path_join("addon.pck")) != OK or p.add_file("res://hello.txt",root.path_join("hello.txt")) != OK or p.flush()!=OK:
        quit(5)
        return
    quit(0)
EOF
"$godot" --headless --path "$out/project" --script "$out/project/make_pack.gd" -- "$out/project" "$out/runtime"
cp "$godot" "$out/runtime/sample.x86_64"
chmod +x "$out/runtime/sample.x86_64"
timeout 60 "$out/runtime/sample.x86_64" --headless --path "$out/runtime" --main-pack "$out/runtime/sample.pck" --quit-after 180 | tee "$out/smoke.log"
grep -Fq YURI_GODOT_BENIGN_OK "$out/smoke.log"
