#!/usr/bin/env bash
set -euo pipefail
godot="$1"
out="$2"
mkdir -p "$out/project" "$out/runtime" "$out/user"
cat > "$out/project/project.godot" <<'EOF'
config_version=5
[application]
config/name="Yuri benign Godot resource smoke"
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
    print("BENIGN_TITLE_READY")
    begin.call_deferred()
func begin():
    await get_tree().process_frame
    var base = OS.get_executable_path().get_base_dir()
    for name in ["core.pck","map.pck","100.pck"]:
        var sibling = base.path_join(name)
        if not FileAccess.file_exists(sibling) or not ProjectSettings.load_resource_pack(sibling, false):
            get_tree().quit(11)
            return
    if FileAccess.file_exists(base.path_join("missing.pck")) or ProjectSettings.load_resource_pack(base.path_join("corrupt.pack")):
        get_tree().quit(12)
        return
    if FileAccess.get_file_as_string("res://hello.txt").strip_edges() != "Yuri benign sibling":
        get_tree().quit(13)
        return
    if not ResourceLoader.exists("res://later.tscn") or ResourceLoader.load_threaded_request("res://later.tscn") != OK:
        get_tree().quit(14)
        return
    var deadline = Time.get_ticks_msec() + 20000
    while ResourceLoader.load_threaded_get_status("res://later.tscn") == ResourceLoader.THREAD_LOAD_IN_PROGRESS:
        if Time.get_ticks_msec() > deadline:
            get_tree().quit(15)
            return
        await get_tree().process_frame
    if ResourceLoader.load_threaded_get_status("res://later.tscn") != ResourceLoader.THREAD_LOAD_LOADED:
        get_tree().quit(16)
        return
    var scene = ResourceLoader.load_threaded_get("res://later.tscn") as PackedScene
    if scene == null or get_tree().change_scene_to_packed(scene) != OK:
        get_tree().quit(17)
EOF
cat > "$out/project/later.tscn" <<'EOF'
[gd_scene load_steps=3 format=3]
[ext_resource type="Script" path="res://later.gd" id="1"]
[ext_resource type="Texture2D" path="res://square.svg" id="2"]
[node name="Later" type="Node2D"]
script = ExtResource("1")
[node name="Sprite" type="Sprite2D" parent="."]
texture = ExtResource("2")
EOF
cat > "$out/project/later.gd" <<'EOF'
extends Node2D
func _ready():
    if $Sprite.texture == null or $Sprite.texture.get_width() != 32:
        get_tree().quit(20)
        return
    var res = load("res://gradient.tres") as Gradient
    if res == null:
        get_tree().quit(21)
        return
    var audio = AudioStreamPlayer.new()
    audio.stream = load("res://tone.wav")
    if audio.stream == null or audio.stream.get_length() < 0.1:
        get_tree().quit(22)
        return
    add_child(audio)
    audio.play()
    if not audio.playing:
        get_tree().quit(28)
        return
    print("BENIGN_AUDIO_STARTED")
    var video: VideoStreamPlayer = null
    if FileAccess.file_exists("res://clip.ogv"):
        video = VideoStreamPlayer.new()
        video.stream = load("res://clip.ogv")
        if video.stream == null:
            get_tree().quit(23)
            return
        add_child(video)
        video.play()
        if not video.is_playing():
            get_tree().quit(29)
            return
        print("BENIGN_VIDEO_STARTED")
    var anim = Animation.new()
    anim.length = 0.1
    var track = anim.add_track(Animation.TYPE_VALUE)
    anim.track_set_path(track, NodePath("Sprite:position:x"))
    anim.track_insert_key(track, 0.0, 0.0)
    anim.track_insert_key(track, 0.1, 10.0)
    var library = AnimationLibrary.new()
    library.add_animation("move",anim)
    var player = AnimationPlayer.new()
    add_child(player)
    player.add_animation_library("",library)
    player.play("move")
    await player.animation_finished
    if abs($Sprite.position.x - 10.0) > 0.01:
        get_tree().quit(24)
        return
    var count = 0
    if FileAccess.file_exists("user://mission.dat"):
        var old = FileAccess.open("user://mission.dat",FileAccess.READ)
        if old == null:
            get_tree().quit(25)
            return
        count = old.get_32()
        old.close()
    count += 1
    var saved = FileAccess.open("user://mission.dat",FileAccess.WRITE)
    if saved == null:
        get_tree().quit(26)
        return
    saved.store_32(count)
    saved.close()
    var check = FileAccess.open("user://mission.dat",FileAccess.READ)
    if check == null or check.get_32() != count:
        get_tree().quit(27)
        return
    check.close()
    audio.stop()
    audio.queue_free()
    if video != null:
        video.stop()
        video.queue_free()
    player.stop()
    player.queue_free()
    res = null
    library = null
    anim = null
    check = null
    saved = null
    await get_tree().process_frame
    await get_tree().process_frame
    print("BENIGN_SCENE_ANIMATION_MEDIA_SAVE_OK count=",count)
    print("YURI_GODOT_BENIGN_OK")
    get_tree().quit.call_deferred(0)
EOF
cat > "$out/project/gradient.tres" <<'EOF'
[gd_resource type="Gradient" format=3]
[resource]
offsets = PackedFloat32Array(0, 1)
colors = PackedColorArray(0, 0, 0, 1, 1, 1, 1, 1)
EOF
cat > "$out/project/square.svg" <<'EOF'
<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32"><rect width="32" height="32" fill="#3498db"/></svg>
EOF
printf 'Yuri benign sibling\n' > "$out/project/hello.txt"
# Synthetic short non-musical test tone and optional generated-color Theora video.
python3 - "$out/project/tone.wav" <<'PY'
import math, struct, sys, wave
with wave.open(sys.argv[1], "wb") as f:
    f.setnchannels(1); f.setsampwidth(2); f.setframerate(8000)
    f.writeframes(b"".join(struct.pack("<h",int(1000*math.sin(2*math.pi*440*i/8000))) for i in range(1600)))
PY
if command -v ffmpeg >/dev/null && ffmpeg -hide_banner -encoders 2>/dev/null | grep libtheora >/dev/null; then
  echo BENIGN_VIDEO_FIXTURE_GENERATED
  ffmpeg -loglevel error -f lavfi -i color=blue:s=32x32:d=0.4 -c:v libtheora -an -y "$out/project/clip.ogv"
fi
"$godot" --headless --editor --path "$out/project" --import --quit
cat > "$out/project/make_pack.gd" <<'EOF'
extends SceneTree
func add_file(p:PCKPacker,root:String,name:String):
    return p.add_file("res://" + name, root.path_join(name)) == OK
func add_import(p:PCKPacker,root:String,name:String):
    var cfg=ConfigFile.new()
    if cfg.load(root.path_join(name + ".import")) != OK:
        return false
    var path=cfg.get_value("remap","path","")
    if path == "":
        return false
    return add_file(p,root,name + ".import") and add_file(p,root,path.trim_prefix("res://"))
func _initialize():
    var args = OS.get_cmdline_user_args()
    var root = args[0]
    var out = args[1]
    var p = PCKPacker.new()
    if p.pck_start(out.path_join("sample.pck")) != OK:
        quit(2)
        return
    for name in ["project.godot", "main.gd", "main.tscn"]:
        if not add_file(p,root,name):
            quit(3)
            return
    if p.flush() != OK:
        quit(4)
        return
    p = PCKPacker.new()
    if p.pck_start(out.path_join("core.pck")) != OK or not add_file(p,root,"hello.txt") or not add_file(p,root,"gradient.tres") or p.flush()!=OK:
        quit(5)
        return
    p = PCKPacker.new()
    if p.pck_start(out.path_join("map.pck")) != OK or not add_file(p,root,"later.tscn") or p.flush()!=OK:
        quit(6)
        return
    p = PCKPacker.new()
    if p.pck_start(out.path_join("100.pck")) != OK or not add_file(p,root,"later.gd") or not add_import(p,root,"square.svg") or not add_import(p,root,"tone.wav"):
        quit(7)
        return
    if FileAccess.file_exists(root.path_join("clip.ogv")) and not add_file(p,root,"clip.ogv"):
        quit(8)
        return
    if p.flush()!=OK:
        quit(9)
        return
    quit(0)
EOF
"$godot" --headless --path "$out/project" --script "$out/project/make_pack.gd" -- "$out/project" "$out/runtime"
cp "$godot" "$out/runtime/sample.x86_64"
chmod +x "$out/runtime/sample.x86_64"
printf 'intentionally not a valid pack\n' > "$out/runtime/corrupt.pack"
( cd "$out/runtime" && sha256sum -- *.pck > "$out/pack-sha256.txt" )
for run in 1 2; do
  XDG_DATA_HOME="$out/user" timeout 60 "$out/runtime/sample.x86_64" --headless --path "$out/runtime" --main-pack "$out/runtime/sample.pck" | tee "$out/smoke-$run.log"
  grep -Fq BENIGN_TITLE_READY "$out/smoke-$run.log"
  grep -Fq BENIGN_AUDIO_STARTED "$out/smoke-$run.log"
  if test -f "$out/project/clip.ogv"; then grep -Fq BENIGN_VIDEO_STARTED "$out/smoke-$run.log"; fi
  grep -Fq "BENIGN_SCENE_ANIMATION_MEDIA_SAVE_OK count=$run" "$out/smoke-$run.log"
  grep -Fq YURI_GODOT_BENIGN_OK "$out/smoke-$run.log"
done
( cd "$out/runtime" && sha256sum -c "$out/pack-sha256.txt" )
