#!/usr/bin/env bash
set -euo pipefail
godot="$1"
spine="$2"
out="$3"
mkdir -p "$out/project/fixture" "$out/runtime"
sample="$spine/examples/spineboy/export"
test -s "$sample/spineboy-pro.skel" && test -s "$sample/spineboy.atlas" && test -s "$sample/spineboy.png"
# Official evaluation sample only; retained in runner-temp, never in the Android APK/artifacts.
cp "$sample/spineboy-pro.skel" "$out/project/fixture/spineboy.spskel"
cp "$sample/spineboy.png" "$out/project/fixture/spineboy.png"
python3 - "$sample/spineboy.atlas" "$out/project/fixture/spineboy.spatlas" <<'PY'
import json,sys,pathlib
atlas=pathlib.Path(sys.argv[1]).read_text()
assert "spineboy.png" in atlas
# The test's generated texture is a stock Godot ResourceSaver .res, not a new codec.
atlas=atlas.replace("spineboy.png","spineboy.res",1)
pathlib.Path(sys.argv[2]).write_text(json.dumps({"source_path":"res://fixture/spineboy.atlas","atlas_data":atlas,"normal_texture_prefix":"n","specular_texture_prefix":"s"}))
PY
cat > "$out/project/project.godot" <<'EOF'
config_version=5
[application]
config/name="Yuri official Spine43 compatibility fixture"
run/main_scene="res://main.scn"
[display]
window/size/viewport_width=640
window/size/viewport_height=480
[rendering]
renderer/rendering_method="gl_compatibility"
environment/defaults/default_clear_color=Color(0.06,0.06,0.06,1)
EOF
cat > "$out/project/make_pack.gd" <<'EOF'
extends SceneTree
func _initialize():
    for name in ["SpineAtlasResource","SpineSkeletonFileResource","SpineSkeletonDataResource","SpineSprite"]:
        if not ClassDB.class_exists(name):
            quit(2)
            return
    var image=Image.load_from_file("res://fixture/spineboy.png")
    if image==null or image.is_empty():
        quit(3)
        return
    var texture=ImageTexture.create_from_image(image)
    if ResourceSaver.save(texture,"res://fixture/spineboy.res")!=OK:
        quit(4)
        return
    var atlas=load("res://fixture/spineboy.spatlas") as SpineAtlasResource
    var skeleton=load("res://fixture/spineboy.spskel") as SpineSkeletonFileResource
    if atlas==null or skeleton==null or atlas.get_textures().is_empty():
        quit(5)
        return
    var data=SpineSkeletonDataResource.new()
    data.atlas_res=atlas
    data.skeleton_file_res=skeleton
    if not data.is_skeleton_data_loaded() or not data.get_version().begins_with("4.3") or data.find_animation("walk")==null:
        quit(6)
        return
    if ResourceSaver.save(data,"res://fixture/spine-data.res")!=OK:
        quit(7)
        return
    # Reload actual binary resource so PackedScene references the saved resource.
    data=load("res://fixture/spine-data.res") as SpineSkeletonDataResource
    var node=Node2D.new()
    node.name="Root"
    node.set_script(load("res://main.gd"))
    var sprite=SpineSprite.new()
    sprite.name="Spine"
    sprite.position=Vector2(320,410)
    sprite.scale=Vector2(0.45,0.45)
    sprite.skeleton_data_res=data
    node.add_child(sprite)
    sprite.owner=node
    var scene=PackedScene.new()
    if scene.pack(node)!=OK or ResourceSaver.save(scene,"res://main.scn")!=OK:
        node.free()
        quit(8)
        return
    node.free()
    var args=OS.get_cmdline_user_args()
    var p=PCKPacker.new()
    if p.pck_start(args[0])!=OK:
        quit(9)
        return
    for name in ["project.godot","main.gd","main.scn","fixture/spineboy.spatlas","fixture/spineboy.spskel","fixture/spineboy.res","fixture/spine-data.res"]:
        if p.add_file("res://"+name,ProjectSettings.globalize_path("res://"+name))!=OK:
            quit(10)
            return
    if p.flush()!=OK:
        quit(11)
        return
    print("SPINE43_REAL_CLASSES_AND_BINARY_FIXTURE_OK")
    quit(0)
EOF
cat > "$out/project/main.gd" <<'EOF'
extends Node2D
func _ready():
    var sprite=$Spine as SpineSprite
    if sprite==null or sprite.get_skeleton()==null:
        get_tree().quit(20)
        return
    var data=sprite.get_skeleton_data_res()
    if data==null or not data.is_skeleton_data_loaded() or not data.get_version().begins_with("4.3"):
        get_tree().quit(21)
        return
    var track=sprite.get_animation_state().set_animation("walk",true,0)
    if track==null:
        get_tree().quit(22)
        return
    await get_tree().create_timer(0.15).timeout
    await RenderingServer.frame_post_draw
    var first=get_viewport().get_texture().get_image()
    if first==null or first.is_empty():
        get_tree().quit(23)
        return
    var time=track.get_track_time()
    await get_tree().create_timer(0.25).timeout
    await RenderingServer.frame_post_draw
    var second=get_viewport().get_texture().get_image()
    if second==null or second.is_empty() or track.get_track_time()<=time:
        get_tree().quit(24)
        return
    var background=second.get_pixel(0,0)
    var changed=0
    for y in range(0,second.get_height(),4):
        for x in range(0,second.get_width(),4):
            if not second.get_pixel(x,y).is_equal_approx(background):
                changed+=1
    if changed<20 or first.get_data()==second.get_data():
        get_tree().quit(25)
        return
    print("SPINE43_PACKED_SCENE_BINARY_ANIMATION_RENDER_OK version=",data.get_version()," samples=",changed)
    get_tree().quit(0)
EOF
# Real software GL frames in an ephemeral Xvfb display; no sample images are returned/published.
export LIBGL_ALWAYS_SOFTWARE=1
timeout 90 xvfb-run -a "$godot" --rendering-method gl_compatibility --audio-driver Dummy --path "$out/project" --script "$out/project/make_pack.gd" -- "$out/runtime/fixture.pck" | tee "$out/generate.log"
grep -Fq SPINE43_REAL_CLASSES_AND_BINARY_FIXTURE_OK "$out/generate.log"
rm -rf "$out/project"
timeout 90 xvfb-run -a "$godot" --rendering-method gl_compatibility --audio-driver Dummy --path "$out/runtime" --main-pack "$out/runtime/fixture.pck" | tee "$out/run.log"
grep -Fq SPINE43_PACKED_SCENE_BINARY_ANIMATION_RENDER_OK "$out/run.log"
echo SPINE43_OFFICIAL_BINARY_RESOURCE_AND_RENDER_PASS
# No runtime/sample fixture artifact is published by this desktop validation job.
rm -rf "$out/runtime"
