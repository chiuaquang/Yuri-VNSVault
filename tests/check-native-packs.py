#!/usr/bin/env python3
import argparse, io, pathlib, struct, tarfile, zipfile
root=pathlib.Path(__file__).resolve().parents[1]
versions=["7.3.5","7.4.11","7.5.3","7.6.3","7.7.1","7.7.3","7.8.4","7.8.7","8.0.3","8.1.3","8.2.3","8.3.3","8.3.4","8.3.7","8.4.1","8.5.0","8.5.3"]
split=['png16','SDL2','SDL2_image','SDL2_ttf','SDL2_gfx','SDL2_mixer','python2.7','pymodules','main']
p=argparse.ArgumentParser();p.add_argument("--version",choices=versions,action="append");a=p.parse_args()
for v in a.version or versions:
 with zipfile.ZipFile(root/"build/renpy-native-assets/engines"/(v+".zip")) as z:
  assert z.testzip() is None
  assert z.read("version.txt").decode()==v
  libs=["lib/lib"+n+".so" for n in split] if v=="7.3.5" else ["lib/librenpython.so"]
  for path in libs:
   lib=z.read(path)
   assert lib[:5]==b"\x7fELF\x02" and struct.unpack_from("<H",lib,18)[0]==183
  if v=="7.3.5":
   assert b"Java_org_libsdl_app_SDLActivity_nativeInit\0" in z.read("lib/libmain.so")
   assert b"Java_org_libsdl_app_SDLActivity_onNativeResize\0" in z.read("lib/libSDL2.so")
  with tarfile.open(fileobj=io.BytesIO(z.read("private.mp3")),mode="r:gz") as t:
   assert b"YURI_SAVE_DIR" in t.extractfile("main.py").read()
   assert not any(x.name.startswith("game/") for x in t)
   if v=="7.3.5":
    assert b"version_tuple = (7, 3, 5," in t.extractfile("renpy/__init__.py").read()
    assert t.getmember("lib/python2.7/site-packages/_renpy.so").size==0
   hook="renpy/yuri_native_translation.py" if v in {"7.3.5","7.4.11","7.8.4","8.0.3","7.5.3","7.6.3","7.7.1","7.7.3","7.8.7","8.3.3","8.3.4","8.5.0"} else "renpy/renplay_translator.py"
   assert t.extractfile(hook).read()==(root/"renpy-plugin/runtime/yuri_native_translation.py").read_bytes(), "Native hook differs: "+v
  with zipfile.ZipFile(io.BytesIO(z.read("plugin.zip"))) as common:
   assert common.testzip() is None and any(x.startswith("assets/x-renpy/x-common/") for x in common.namelist())
  if v=="7.8.4": assert "lib/librencompat.so" in z.namelist()
 print("PASS engine asset",v,"ARM64 + main.py + common + no game files")
