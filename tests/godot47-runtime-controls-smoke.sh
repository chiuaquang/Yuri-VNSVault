#!/usr/bin/env bash
set -euo pipefail
engine="$(realpath "$1")"; work="$(realpath -m "$2")"
test ! -e "$work";mkdir -p "$work"
trap 'if [[ -n "${pid:-}" ]]; then kill "$pid" 2>/dev/null || true; fi; rm -rf "$work"' EXIT
cat > "$work/project.godot" <<'GODOT'
config_version=5
[application]
config/name="Yuri Input QA"
[display]
window/size/viewport_width=640
window/size/viewport_height=400
[rendering]
renderer/rendering_method="gl_compatibility"
GODOT
cat > "$work/qa.gd" <<'GDSCRIPT'
extends SceneTree
func _initialize():
    call_deferred("_run")
func _run():
    var scene := Node2D.new()
    root.add_child(scene)
    var marker := ColorRect.new()
    marker.size = Vector2(40,40)
    marker.position = Vector2(200,200)
    marker.color = Color.GREEN
    scene.add_child(marker)
    await create_timer(0.5).timeout
    var frames := Engine.get_frames_drawn()
    var both := false
    var released := false
    var enter := false
    print("YURI_INPUT_READY")
    var start := Time.get_ticks_msec()
    while Time.get_ticks_msec()-start < 8000:
        await process_frame
        if Input.is_physical_key_pressed(KEY_UP) and Input.is_physical_key_pressed(KEY_Z):
            both = true
            marker.position.y -= 1
        if both and not Input.is_physical_key_pressed(KEY_UP) and not Input.is_physical_key_pressed(KEY_Z):
            released = true
        if Input.is_physical_key_pressed(KEY_ENTER):
            enter = true
        if both and released and enter and marker.position.y < 200 and Engine.get_frames_drawn() > frames:
            print("YURI_INPUT_SCENE_FRAMES_OK frames=",Engine.get_frames_drawn()-frames)
            quit()
            return
    print("YURI_INPUT_FAILED both=",both," release=",released," enter=",enter," frames=",Engine.get_frames_drawn()-frames)
    quit(1)
GDSCRIPT
"$engine" --path "$work" --rendering-method gl_compatibility --audio-driver Dummy --script res://qa.gd > "$work/log" 2>&1 &
pid=$!
for i in {1..80}; do grep -q YURI_INPUT_READY "$work/log" && break;kill -0 "$pid";sleep .1;done
grep -q YURI_INPUT_READY "$work/log"
win="$(xdotool search --name 'Yuri Input QA' | head -1)"
xdotool windowfocus --sync "$win"
xdotool keydown Up
xdotool keydown z
sleep .45
xdotool keyup Up
xdotool keyup z
sleep .2
xdotool keydown Return
sleep .25
xdotool keyup Return
wait "$pid";pid=
cat "$work/log"
grep -q YURI_INPUT_SCENE_FRAMES_OK "$work/log"
