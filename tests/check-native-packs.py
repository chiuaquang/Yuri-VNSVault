#!/usr/bin/env python3
import io, pathlib, struct, tarfile, zipfile
root=pathlib.Path(__file__).resolve().parents[1]
versions=["7.4.11","7.5.3","7.7.1","7.8.4","8.0.3","8.1.3","8.2.3","8.3.3","8.3.4","8.3.7","8.4.1","8.5.0","8.5.3"]
for v in versions:
 with zipfile.ZipFile(root/"build/renpy-native-assets/engines"/(v+".zip")) as z:
  assert z.testzip() is None
  assert z.read("version.txt").decode()==v
  lib=z.read("lib/librenpython.so")
  assert lib[:5]==b"\x7fELF\x02" and struct.unpack_from("<H",lib,18)[0]==183
  with tarfile.open(fileobj=io.BytesIO(z.read("private.mp3")),mode="r:gz") as t:
   assert b"YURI_SAVE_DIR" in t.extractfile("main.py").read()
   assert not any(x.name.startswith("game/") for x in t)
   hook="renpy/yuri_native_translation.py" if v in {"7.4.11","7.8.4","8.0.3","7.5.3","7.7.1","8.3.3","8.3.4","8.5.0"} else "renpy/renplay_translator.py"
   assert t.extractfile(hook).read()==(root/"renpy-plugin/runtime/yuri_native_translation.py").read_bytes(), "Native hook differs: "+v
  with zipfile.ZipFile(io.BytesIO(z.read("plugin.zip"))) as common:
   assert common.testzip() is None and any(x.startswith("assets/x-renpy/x-common/") for x in common.namelist())
  if v=="7.8.4": assert "lib/librencompat.so" in z.namelist()
 print("PASS engine asset",v,"ARM64 + main.py + common + no game files")
