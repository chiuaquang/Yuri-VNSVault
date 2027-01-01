#!/usr/bin/env bash
set -euo pipefail
godot="$1"
out="$2"
mkdir -p "$out/project/.godot/imported" "$out/runtime"
cat > "$out/project/project.godot" <<'EOF'
config_version=5
[application]
config/name="Yuri portable PC import fixture"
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
    var base = OS.get_executable_path().get_base_dir()
    if not ProjectSettings.load_resource_pack(base.path_join("core.pck"),false):
        get_tree().quit(11)
        return
    if OS.has_feature("android") or not OS.has_feature("pc"):
        get_tree().quit(12)
        return
    var target = "res://.godot/imported/black.png-fixture.pc.res"
    var actual = ResourceLoader.load(target,"",ResourceLoader.CACHE_MODE_IGNORE) as PortableCompressedTexture2D
    if actual == null or actual.get_width() != 16:
        get_tree().quit(13)
        return
    actual = null
    # Exact observed PC-only import shape, using an original generated fixture.
    var tex = ResourceLoader.load("res://assets/100/images/black.png","",ResourceLoader.CACHE_MODE_IGNORE) as PortableCompressedTexture2D
    if tex == null or tex.get_width() != 16 or tex.get_height() != 16:
        get_tree().quit(14)
        return
    print("PORTABLE_PC_ORIGINAL_IMPORT_OK")
    var simulate = OS.has_environment("YURI_EXPECT_ANDROID_IMPORT")
    var mixed = ResourceLoader.load("res://assets/100/images/mixed.png","",ResourceLoader.CACHE_MODE_IGNORE) as PortableCompressedTexture2D
    if mixed == null or mixed.get_width() != (8 if simulate else 16):
        get_tree().quit(20)
        return
    if simulate:
        print("PORTABLE_MOBILE_PRIORITY_OK")
        if ResourceLoader.load("res://assets/100/images/wrong.png","",ResourceLoader.CACHE_MODE_IGNORE) != null:
            get_tree().quit(21)
            return
        if ResourceLoader.load("res://assets/100/images/missing.png","",ResourceLoader.CACHE_MODE_IGNORE) != null:
            get_tree().quit(22)
            return
        print("PORTABLE_WRONG_TYPE_AND_MISSING_REJECTED")
    mixed = null
    # Simulate unsupported platform tag on stock desktop Godot; demonstrates empty-remap failure.
    var unsupported = ResourceLoader.load("res://assets/100/images/unsupported.png","",ResourceLoader.CACHE_MODE_IGNORE)
    if unsupported != null:
        get_tree().quit(15)
        return
    print("UNSUPPORTED_FEATURE_IMPORT_REPRODUCED")
    # The fallback policy unit test chooses exactly the existing binary path.
    # Verify actual stock ResourceLoader and threaded decode of that binary via a synthetic resolved import.
    var resolved = "res://assets/100/images/resolved.png"
    if not ResourceLoader.exists(resolved) or ResourceLoader.load_threaded_request(resolved) != OK:
        get_tree().quit(16)
        return
    var deadline = Time.get_ticks_msec()+10000
    while ResourceLoader.load_threaded_get_status(resolved) == ResourceLoader.THREAD_LOAD_IN_PROGRESS:
        if Time.get_ticks_msec() > deadline:
            get_tree().quit(17)
            return
        await get_tree().process_frame
    if ResourceLoader.load_threaded_get_status(resolved) != ResourceLoader.THREAD_LOAD_LOADED:
        get_tree().quit(18)
        return
    var decoded = ResourceLoader.load_threaded_get(resolved) as PortableCompressedTexture2D
    if decoded == null or decoded.get_width() != 16 or decoded.get_height() != 16:
        get_tree().quit(19)
        return
    print("PORTABLE_RESOLVED_THREADED_RESOURCE_OK")
    tex = null
    decoded = null
    get_tree().quit.call_deferred(0)
EOF
cat > "$out/project/make_pack.gd" <<'EOF'
extends SceneTree
func add_file(p:PCKPacker,root:String,name:String):
    return p.add_file("res://"+name,root.path_join(name)) == OK
func _initialize():
    var args=OS.get_cmdline_user_args()
    var root=args[0]
    var out=args[1]
    var dir_name=root.path_join("assets/100/images")
    DirAccess.make_dir_recursive_absolute(dir_name)
    var target=".godot/imported/black.png-fixture.pc.res"
    var image=Image.create_empty(16,16,false,Image.FORMAT_RGBA8)
    image.fill(Color.BLACK)
    var texture=PortableCompressedTexture2D.new()
    texture.set_keep_compressed_buffer(true)
    texture.create_from_image(image,PortableCompressedTexture2D.COMPRESSION_MODE_LOSSLESS)
    if ResourceSaver.save(texture,root.path_join(target)) != OK:
        quit(2)
        return
    var mobile_target=".godot/imported/black.png-fixture.mobile.res"
    var mobile_image=Image.create_empty(8,8,false,Image.FORMAT_RGBA8)
    mobile_image.fill(Color.GREEN)
    var mobile_texture=PortableCompressedTexture2D.new()
    mobile_texture.set_keep_compressed_buffer(true)
    mobile_texture.create_from_image(mobile_image,PortableCompressedTexture2D.COMPRESSION_MODE_LOSSLESS)
    if ResourceSaver.save(mobile_texture,root.path_join(mobile_target)) != OK:
        quit(23)
        return
    var wrong_target=".godot/imported/wrong.png-fixture.pc.res"
    if ResourceSaver.save(Gradient.new(),root.path_join(wrong_target)) != OK:
        quit(24)
        return
    var prefix='[remap]\n\nimporter="fixture.dual_webp"\ntype="PortableCompressedTexture2D"\n'
    for item in ["mixed","wrong","missing"]:
        var file=FileAccess.open(dir_name.path_join(item+".png.import"),FileAccess.WRITE)
        if file==null:
            quit(25)
            return
        if item=="mixed":
            file.store_string(prefix+'path.pc="res://'+target+'"\npath.mobile="res://'+mobile_target+'"\n')
        elif item=="wrong":
            file.store_string(prefix+'path.pc="res://'+wrong_target+'"\n')
        else:
            file.store_string(prefix+'path.pc="res://.godot/imported/missing.pc.res"\n')
        file.close()
    # Mirror structure (not contents) of reported .import, including EOF after [remap].
    for f in ["black","unsupported","resolved"]:
        var key="path.pc" if f=="black" else ("path.yuri_unsupported_platform" if f=="unsupported" else "path")
        var file=FileAccess.open(dir_name.path_join(f+".png.import"),FileAccess.WRITE)
        if file==null:
            quit(3)
            return
        file.store_string('[remap]\n\nimporter="fixture.dual_webp"\ntype="PortableCompressedTexture2D"\n'+key+'="res://'+target+'"\n')
        file.close()
    var p=PCKPacker.new()
    if p.pck_start(out.path_join("sample.pck")) != OK:
        quit(4)
        return
    for name in ["project.godot","main.tscn","main.gd"]:
        if not add_file(p,root,name):
            quit(5)
            return
    if p.flush()!=OK:
        quit(6)
        return
    p=PCKPacker.new()
    if p.pck_start(out.path_join("core.pck"))!=OK or not add_file(p,root,target):
        quit(7)
        return
    if not add_file(p,root,mobile_target) or not add_file(p,root,wrong_target):
        quit(26)
        return
    for f in ["black","unsupported","resolved","mixed","wrong","missing"]:
        if not add_file(p,root,"assets/100/images/"+f+".png.import"):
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
( cd "$out/runtime" && sha256sum -- *.pck > "$out/pack-sha256.txt" )
timeout 60 "$out/runtime/sample.x86_64" --headless --path "$out/runtime" --main-pack "$out/runtime/sample.pck" 2>&1 | tee "$out/smoke.log"
grep -Fq PORTABLE_PC_ORIGINAL_IMPORT_OK "$out/smoke.log"
grep -Fq UNSUPPORTED_FEATURE_IMPORT_REPRODUCED "$out/smoke.log"
grep -Fq PORTABLE_RESOLVED_THREADED_RESOURCE_OK "$out/smoke.log"
( cd "$out/runtime" && sha256sum -c "$out/pack-sha256.txt" )
if test "$#" -ge 3; then
  patched="$3"
  cp "$patched" "$out/runtime/sample.x86_64"
  chmod +x "$out/runtime/sample.x86_64"
  export YURI_EXPECT_ANDROID_IMPORT=1 YURI_GODOT_PACK_DIAG="$out/native.log"
  timeout 60 "$out/runtime/sample.x86_64" --headless --path "$out/runtime" --main-pack "$out/runtime/sample.pck" 2>&1 | tee "$out/patched-smoke.log"
  grep -Fq PORTABLE_PC_ORIGINAL_IMPORT_OK "$out/patched-smoke.log"
  grep -Fq PORTABLE_MOBILE_PRIORITY_OK "$out/patched-smoke.log"
  grep -Fq PORTABLE_WRONG_TYPE_AND_MISSING_REJECTED "$out/patched-smoke.log"
  grep -Fq PORTABLE_RESOLVED_THREADED_RESOURCE_OK "$out/patched-smoke.log"
  hash=$(printf %s 'res://.godot/imported/black.png-fixture.pc.res' | sha256sum | cut -c1-16)
  grep -Fq "RESOURCE_PC_PORTABLE_FALLBACK res $hash 0" "$out/native.log"
  test "$(grep -c 'RESOURCE_PC_PORTABLE_REJECTED res ' "$out/native.log")" -ge 2
  ( cd "$out/runtime" && sha256sum -c "$out/pack-sha256.txt" )
  echo PATCHED_ANDROID_IMPORT_SIMULATION_OK
fi
