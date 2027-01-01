#!/usr/bin/env bash
set -euo pipefail
godot="$1"; work="$2"; id=01234567-89ab-cdef-0123-456789abcdef; mkdir -p "$work/project" "$work/files/games/$id"
cat > "$work/project/project.godot" <<'GODOT'
config_version=5
[application]
config/name="Yuri Save Fixture"
config/use_custom_user_dir=true
config/custom_user_dir_name="userdata"
GODOT
cat > "$work/project/save.gd" <<'GDSCRIPT'
extends SceneTree
func _initialize():
    var ud = OS.get_user_data_dir()
    assert(ProjectSettings.globalize_path("user://") == ud + "/" or ProjectSettings.globalize_path("user://") == ud)
    assert(DirAccess.make_dir_recursive_absolute("user://Saves") == OK)
    var f = FileAccess.open("user://Saves/Saves1", FileAccess.WRITE)
    assert(f != null)
    f.store_string("synthetic fixture state")
    f.flush()
    f.close()
    assert(FileAccess.get_file_as_string("user://Saves/Saves1") == "synthetic fixture state")
    print("YURI_SAVE_WRITE_CLOSE_OK")
    quit(0)
GDSCRIPT
XDG_DATA_HOME="$work/files/games/$id" timeout 45s "$godot" --headless --path "$work/project" --script res://save.gd | tee "$work/log"
grep -F YURI_SAVE_WRITE_CLOSE_OK "$work/log"
test "$(cat "$work/files/games/$id/userdata/Saves/Saves1")" = 'synthetic fixture state'
