#!/usr/bin/env bash
set -euo pipefail
godot="$1"
out="$2"
mkdir -p "$out/project" "$out/runtime" "$out/user"
cat > "$out/project/project.godot" <<'EOF'
config_version=4
[application]
config/name="Yuri benign Godot3 resource smoke"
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
    print("BENIGN3_TITLE_READY")
    call_deferred("begin")
func begin():
    var base = OS.get_executable_path().get_base_dir()
    var f = File.new()
    for name in ["core.pck","map.pck","100.pck"]:
        var sibling = base.plus_file(name)
        if not f.file_exists(sibling) or not ProjectSettings.load_resource_pack(sibling, false):
            get_tree().quit(11)
            return
    if f.file_exists(base.plus_file("missing.pck")) or ProjectSettings.load_resource_pack(base.plus_file("corrupt.pack")):
        get_tree().quit(12)
        return
    if f.open("res://hello.txt", File.READ) != OK or f.get_as_text().strip_edges() != "Yuri benign sibling":
        get_tree().quit(13)
        return
    f.close()
    if not ResourceLoader.exists("res://later.tscn"):
        get_tree().quit(14)
        return
    var scene = ResourceLoader.load("res://later.tscn")
    if not scene is PackedScene or get_tree().change_scene_to(scene) != OK:
        get_tree().quit(15)
EOF
cat > "$out/project/later.tscn" <<'EOF'
[gd_scene load_steps=2 format=2]
[ext_resource type="Script" path="res://later.gd" id=1]
[node name="Later" type="Node2D"]
script = ExtResource( 1 )
[node name="Sprite" type="Sprite" parent="."]
EOF
cat > "$out/project/later.gd" <<'EOF'
extends Node2D
func _ready():
    var image = Image.new()
    if image.load("res://square.png") != OK or image.get_width() != 32 or image.get_height() != 32:
        get_tree().quit(20)
        return
    var texture = ImageTexture.new()
    texture.create_from_image(image)
    $Sprite.texture = texture
    var gradient = load("res://gradient.tres")
    if not gradient is Gradient:
        get_tree().quit(21)
        return
    var audio = AudioStreamPlayer.new()
    audio.stream = load("res://silent.tres")
    if audio.stream == null or audio.stream.get_length() < 0.1:
        get_tree().quit(22)
        return
    add_child(audio)
    audio.play()
    if not audio.playing:
        get_tree().quit(23)
        return
    print("BENIGN3_AUDIO_STARTED")
    var video = VideoPlayer.new()
    video.stream = load("res://clip.ogv")
    if video.stream == null:
        get_tree().quit(24)
        return
    add_child(video)
    video.play()
    if not video.is_playing():
        get_tree().quit(25)
        return
    print("BENIGN3_VIDEO_STARTED")
    var anim = Animation.new()
    anim.length = 0.1
    var track = anim.add_track(Animation.TYPE_VALUE)
    anim.track_set_path(track, NodePath("Sprite:position:x"))
    anim.track_insert_key(track,0.0,0.0)
    anim.track_insert_key(track,0.1,10.0)
    var player = AnimationPlayer.new()
    add_child(player)
    if player.add_animation("move",anim) != OK:
        get_tree().quit(26)
        return
    player.play("move")
    yield(player,"animation_finished")
    if abs($Sprite.position.x-10.0) > 0.01:
        get_tree().quit(27)
        return
    var f = File.new()
    var count = 0
    if f.file_exists("user://mission.dat"):
        if f.open("user://mission.dat", File.READ) != OK or f.get_len() != 4:
            get_tree().quit(28)
            return
        count = f.get_32()
        f.close()
    count += 1
    if f.open("user://mission.dat",File.WRITE) != OK:
        get_tree().quit(29)
        return
    f.store_32(count)
    f.close()
    if f.open("user://mission.dat",File.READ) != OK or f.get_len()!=4 or f.get_32()!=count:
        get_tree().quit(30)
        return
    f.close()
    yield(get_tree().create_timer(0.6),"timeout")
    audio.stop()
    video.stop()
    audio.stream=null
    video.stream=null
    audio.queue_free()
    video.queue_free()
    player.stop()
    player.queue_free()
    yield(get_tree(),"idle_frame")
    print("BENIGN3_SCENE_ANIMATION_MEDIA_SAVE_OK count=",count)
    print("YURI_GODOT3_BENIGN_OK")
    get_tree().quit(0)
EOF
cat > "$out/project/gradient.tres" <<'EOF'
[gd_resource type="Gradient" format=2]
[resource]
offsets = PoolRealArray( 0, 1 )
colors = PoolColorArray( 0, 0, 0, 1, 1, 1, 1, 1 )
EOF
printf 'Yuri benign sibling\n' > "$out/project/hello.txt"
# Generated image fixture, 32x32 RGBA, no game content.
python3 - "$out/project/square.png" <<'PY'
import struct, zlib, sys
def chunk(t,d):
    return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
raw=b"".join(b"\x00"+bytes((52,152,219,255))*32 for _ in range(32))
with open(sys.argv[1],"wb") as f:
    f.write(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">2I5B",32,32,8,6,0,0,0))+chunk(b"IDAT",zlib.compress(raw))+chunk(b"IEND",b""))
PY
# Same generated-color silent Theora test fixture as the native Godot 4 smoke.
base64 -d > "$out/project/clip.ogv" <<'OGV'
T2dnUwACAAAAAAAAAACE/06YAAAAAM2GAvQBKoB0aGVvcmEDAgEABAAEAABAAABAAAAAAAAZAAAA
AQAAAQAAAQADDUAAwE9nZ1MAAAAAAAAAAAAAhP9OmAEAAABZYKtODj7///////////////+IgXRo
ZW9yYQwAAABMYXZmNjEuNy4xMDMBAAAAHwAAAGVuY29kZXI9TGF2YzYxLjE5LjEwMSBsaWJ0aGVv
cmGCdGhlb3Jhn5MMyqqqqqqoiIiGZmZmZmREREREREREAAAAAAAAAAARba5TZ5LI/FYS/Hg5W2zm
KvVoq1QoEykkWhD+eTmbjWZTCXiyVSmTiSSCGQh8PB2OBqNBgLxWKhQJBGIhCHw8HAyGAsFAiDgV
FtrlNnksj8VhL8eDlbbOYq9WirVCgTKSRaEP55OZuNZlMJeLJVKZOJJIIZCHw8HY4Go0GAvFYqFA
kEYiEIfDwcDIYCwUCIOBQLDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw
8PDw8PDw8PDw8PDw8PDw8PDw8PDw8PDw8MDA8SFBQVDQ0OERIVFRQODg8SFBUVFQ4QERMUFRUVEB
EUFRUVFRUSExQVFRUVFRQVFRUVFRUVFRUVFRUVFRUQDAsQFBkbHA0NDhIVHBwbDg0QFBkcHBwOEB
MWGx0dHBETGRwcHh4dFBgbHB0eHh0bHB0dHh4eHh0dHR0eHh4dEAsKEBgoMz0MDA4TGjo8Nw4NEB
goOUU4DhEWHTNXUD4SFiU6RG1nTRgjN0BRaHFcMUBOV2d5eGVIXF9icGRnYxMTExMTExMTExMTEx
MTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMTExMSEhUZGh
oaGhIUFhoaGhoaFRYZGhoaGhoZGhoaGhoaGhoaGhoaGhoaGhoaGhoaGhoaGhoaGhoaGhoaGhoaGh
oaERIWHyQkJCQSFBgiJCQkJBYYISQkJCQkHyIkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJC
QkJCQkJCQkJBESGC9jY2NjEhUaQmNjY2MYGjhjY2NjYy9CY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2
NjY2NjY2NjY2NjY2NjY2MVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFRUVFR
UVFRUVFRUVFRUVFRUVFRUVFRUVFRUVEhISFRcYGRsSEhUXGBkbHBIVFxgZGxwdFRcYGRscHR0XGB
kbHB0dHRgZGxwdHR0eGRscHR0dHh4bHB0dHR4eHhERERQXGhwgEREUFxocICIRFBcaHCAiJRQXGh
wgIiUlFxocICIlJSUaHCAiJSUlKRwgIiUlJSkqICIlJSUpKioQEBAUGBwgKBAQFBgcICgwEBQYHC
AoMEAUGBwgKDBAQBgcICgwQEBAHCAoMEBAQGAgKDBAQEBggCgwQEBAYICAB8Xlx0fV7c7D8vrrAa
Zid8hRvB1RN7csxFuo43wH7lEkS9wbGS+tVSNMyuxdiECcjB7R1Ml85htasNjKpSvPt3D8k7iGmZ
XYuxBC+RR4arUGxkvH5y7mJXR7R5Jwn3VUhBiuap91VIrsaCM5TSg9o867khwMrWY2+cP4rwvBLz
t/wnHaYe0edSRMYC6tZmU1BrvhktIUf2gXoU8bHMuyNA7lB7R51ym213sFcFKowIviT/i0Wscg+4
RDubX+4haRsMxZWgN05K5FD3bzqS9VSVCPM4TpWs2C43ihFdgaSByeKHu3Xf/2TG8tgpB7PAtOs7
jixWYw+Ayo5GjUTSybX/1KW52RxYfB8nBNLJtHgt4DPq6BZWBFpjyZX/1KW5Ca0evOwG1EX/A9j5
fQm5hOz6W2CtcCaWTXTFAeZO71VIgCTX69y9TiaXag3Os2ES1DcLKw0/xR5HfnCqkpQF0Z1kxKNf
hZWLycml2keduHMQh3HubB/pbUUoCK5wxetZRZWPJF/bdyE21H2YjMOhP/pkthqKUCOEWVm68+1J
5n7ahES5sOhaZPdOC5j4kc91FVIsrF8ofe+A2on/16Z4RiKQZcMU3NouO9N4YAvrWaiA6h4bfLqh
TitbnnJ2iPSVRNJH+aZGE+YXzq7Ah/OncW2K59AKamlocOUYTSvaJPNcjDfMGrmG9pOV2MbgI9v3
B3ECZ7RLJ51UpzMn0C1huA87Ngom9lkiaw3t5yvFZmDl1HpkuP+PiqlawgD69jAT5Nxr2i6cwiyt
cwHhK2KJvZI9C1m/4VUil8RvO/ydxmgsFdzdgGpMbUeyyRNOi1k5hMb6hVSMuTrOE/xuDhGExQ21
9l07sV2kG5fOEnkWHwgqUkbvC0P2KTytY4nHLqJDc3DMGlDbX2aXK/4UuJxizaIkZITS7a3HN537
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
OGV

cat > "$out/project/make_pack.gd" <<'EOF'
extends SceneTree
func add_files(p,root,names):
    for name in names:
        if p.add_file("res://"+name,root.plus_file(name))!=OK:
            return false
    return p.flush()==OK
func _init():
    var root = OS.get_environment("YURI_TEST_PROJECT")
    var out = OS.get_environment("YURI_TEST_RUNTIME")
    var sample=AudioStreamSample.new()
    sample.format=AudioStreamSample.FORMAT_16_BITS
    sample.mix_rate=8000
    sample.stereo=false
    var bytes=PoolByteArray()
    bytes.resize(3200)
    for i in range(bytes.size()):
        bytes[i]=0
    sample.data=bytes
    if ResourceSaver.save(root.plus_file("silent.tres"),sample)!=OK:
        quit(2)
        return
    var packs={"sample.pck":["project.godot","main.gd","main.tscn"],"core.pck":["hello.txt","gradient.tres"],"map.pck":["later.tscn"],"100.pck":["later.gd","square.png","silent.tres","clip.ogv"]}
    for pack in packs:
        var p=PCKPacker.new()
        if p.pck_start(out.plus_file(pack))!=OK or not add_files(p,root,packs[pack]):
            quit(3)
            return
    quit(0)
EOF
YURI_TEST_PROJECT="$out/project" YURI_TEST_RUNTIME="$out/runtime" "$godot" --path "$out/project" --script "$out/project/make_pack.gd"
cp "$godot" "$out/runtime/sample.x86_64"
chmod +x "$out/runtime/sample.x86_64"
printf "bad-pack" > "$out/runtime/corrupt.pack"
for expected in 1 2; do
    XDG_DATA_HOME="$out/user" timeout 60 "$out/runtime/sample.x86_64" --path "$out/runtime" --main-pack "$out/runtime/sample.pck" | tee "$out/smoke-$expected.log"
    grep -Fq BENIGN3_AUDIO_STARTED "$out/smoke-$expected.log"
    grep -Fq BENIGN3_VIDEO_STARTED "$out/smoke-$expected.log"
    grep -Fq "BENIGN3_SCENE_ANIMATION_MEDIA_SAVE_OK count=$expected" "$out/smoke-$expected.log"
    grep -Fq YURI_GODOT3_BENIGN_OK "$out/smoke-$expected.log"
done
