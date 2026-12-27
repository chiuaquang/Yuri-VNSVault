#!/usr/bin/env python3
"""Verify the official native packs against the exact pinned release payloads."""
import argparse, hashlib, io, json, pathlib, struct, tarfile, zipfile

root=pathlib.Path(__file__).resolve().parents[1]
p=argparse.ArgumentParser()
p.add_argument("--cache",type=pathlib.Path,default=root/"build/downloads-renpy-official")
p.add_argument("--assets",type=pathlib.Path,default=root/"build/renpy-native-assets/engines")
a=p.parse_args()
pins=json.loads((root/"tools/official-renpy-pins.json").read_text())
def digest(path):
 with path.open("rb") as f:
  h=hashlib.sha256()
  for data in iter(lambda:f.read(1048576),b""):h.update(data)
  return h.hexdigest()
for v,entry in pins.items():
 prefix=f"renpy-{v}-sdk/"
 sdk_path=a.cache/f"renpy-{v}-sdk.zip";rapt_path=a.cache/f"renpy-{v}-rapt.zip"
 assert digest(sdk_path)==entry["sdk"] and digest(rapt_path)==entry["rapt"]
 with zipfile.ZipFile(sdk_path) as sdk,zipfile.ZipFile(rapt_path) as rapt,zipfile.ZipFile(a.assets/f"{v}.zip") as pack:
  assert pack.testzip() is None
  assert set(pack.namelist())=={"private.mp3","plugin.zip","lib/librenpython.so","version.txt","yuri-live-v1"}
  assert pack.read("version.txt").decode()==v
  lib=pack.read("lib/librenpython.so")
  original=rapt.read("rapt/prototype/renpyandroid/src/main/jniLibs/arm64-v8a/librenpython.so")
  assert lib==original and struct.unpack_from("<H",lib,18)[0]==183
  assert b"SDL_main\0" in lib and b"Py_Initialize\0" in lib
  with tarfile.open(fileobj=io.BytesIO(pack.read("private.mp3")),mode="r:gz") as tar:
   members=tar.getmembers()
   assert all(m.isfile() and not pathlib.PurePosixPath(m.name).is_absolute() and ".." not in pathlib.PurePosixPath(m.name).parts for m in members),v
   assert len({m.name for m in members})==len(members)
   main=tar.extractfile("main.py").read()
   assert b"YURI_GAME_ROOT" in main and b"YURI_SAVE_DIR" in main and b"Yuri translation: install" in main
   hook="renpy/yuri_native_translation.py";overlay="renpy/common/99_yuri_native_translation.rpy"
   assert tar.extractfile(hook).read()==(root/"renpy-plugin/runtime/yuri_native_translation.py").read_bytes()
   for m in members:
    if m.name in ("main.py",hook,overlay):continue
    assert m.name.startswith("renpy/") or m.name.startswith("lib/python"+entry["python"]+"/"),m.name
    assert tar.extractfile(m).read()==sdk.read(prefix+m.name),m.name
  with zipfile.ZipFile(io.BytesIO(pack.read("plugin.zip"))) as common:
   assert common.testzip() is None
   count=0
   for n in common.namelist():
    if not n.startswith("assets/x-renpy/x-common/"):continue
    original=prefix+"/".join(s[2:] for s in n.split("/")[1:])
    assert common.read(n)==sdk.read(original),n
    count+=1
   assert count>=50 and common.read("licenses/renpy-LICENSE.txt")==sdk.read(prefix+"LICENSE.txt") and common.read("licenses/renpy-dependencies.html")==sdk.read(prefix+"doc/license.html")
  print(f"PASS {v}: exact official AArch64 library + Python {entry['python']} + {count} common assets + source license + Yuri bootstrap + no sample game")
