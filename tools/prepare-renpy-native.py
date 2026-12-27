#!/usr/bin/env python3
"""Reproducibly pack only ARM64 native Ren'Py plugin engines into the companion APK."""
import argparse, pathlib, hashlib, zipfile, tempfile, shutil, urllib.request, os, json, tarfile, io, re
ROOT=pathlib.Path(__file__).resolve().parents[1]
PINS={
 "8.1.3":("0.3.1","70f9edeedbeaecc5347e00f5ebbeb76322a3e114a1fb4b96c6a3a2792f38ba3a"),
 "8.2.3":("0.3.1","9dc92b7ba17d2adc1619327496902c0e28588df78da7f7a28ee722c9b8280b3d"),
 "8.3.7":("0.3","31b24bc52235a4ec0b2306e235bcc6508d53cf5965fc79ddd59652babd14b4cf"),
 "8.4.1":("0.3.1","43a0192a4ae1ff3439f06f9b337303801a6da75c01294c141e3892219c76162d"),
 "8.5.3":("0.3.1","9342bae72538830782295b9fc88d99ed58329bec2958ffdb6f2be8e9c3c961fb")}
def sha(path):
 h=hashlib.sha256()
 with path.open("rb") as f:
  for block in iter(lambda:f.read(1<<20),b""): h.update(block)
 return h.hexdigest()
LEGACY={"7.4.11":("7411","lib7411renpython.so"),"7.8.4":("784","librenpython.so"),"8.0.3":("803","lib803renpython.so")}
def private_with_common(private,common=None):
 # Preserve only runtime files. Keep all common files under renpy/common, no game files.
 out=io.BytesIO()
 with tarfile.open(fileobj=io.BytesIO(private),mode="r:gz") as source,tarfile.open(fileobj=out,mode="w:gz") as target:
  for item in source:
   path=item.name.lstrip("./")
   if not path or path=="main.pyc" or path=="main.pyo" or path=="game" or path.startswith("game/"):continue
   if item.issym() or item.islnk():raise RuntimeError("Unexpected runtime symlink")
   if ".." in item.name.split("/") or item.name.startswith("/"):raise RuntimeError("Unsafe runtime path")
   if item.isfile():
    data=source.extractfile(item).read()
    if path=="main.py":
     text=data.decode("utf-8")
     text,count=re.subn(r"(?m)^(def path_to_saves[^\n]*:[^\n]*)$",lambda m:m.group(1).rstrip()+"\n    if os.environ.get('YURI_SAVE_DIR'):\n        return os.environ['YURI_SAVE_DIR']\n",text,count=1)
     if count!=1: raise RuntimeError("main.py save anchor not found")
     data=text.encode("utf-8")
    item.size=len(data);target.addfile(item,io.BytesIO(data))
   elif item.isdir():target.addfile(item)
  if common:
   with tarfile.open(fileobj=io.BytesIO(common),mode="r:gz") as archive:
    for item in archive:
     if not item.isfile():continue
     n=item.name.lstrip("./")
     if not n or ".." in item.name.split("/") or item.name.startswith("/"):raise RuntimeError("Unsafe common path")
     item.name="renpy/common/"+n;data=archive.extractfile(item).read();item.size=len(data)
     target.addfile(item,io.BytesIO(data))
 return out.getvalue()
def fetch_mine(path,cache):
 pins=json.loads((ROOT/"tools/mine-renpy-pins.json").read_text()); dest=cache/path;dest.parent.mkdir(parents=True,exist_ok=True)
 if not dest.exists():
  tmp=dest.with_suffix(dest.suffix+".part")
  with urllib.request.urlopen("https://raw.githubusercontent.com/New-Traduction-Club/MINE-SE/"+pins["commit"]+"/"+path) as r,tmp.open("wb") as w:shutil.copyfileobj(r,w)
  tmp.replace(dest)
 if sha(dest)!=pins["files"][path]["sha256"]:raise RuntimeError("MINE checksum mismatch "+path)
 return dest.read_bytes()
def stage_legacy(version, cache, out):
 code,lib=LEGACY[version];base=f"renpyandroid/src/main/assets/renpy{code}/";libbase="renpyandroid/src/main/jniLibs/arm64-v8a/"
 private=fetch_mine(base+"private.mp3",cache);common=fetch_mine(base+"common.mp3",cache)
 inner=io.BytesIO()
 with zipfile.ZipFile(inner,"w",zipfile.ZIP_DEFLATED) as p:
  p.writestr("renplay-plugin.txt","renpy="+version)
  with tarfile.open(fileobj=io.BytesIO(common),mode="r:gz") as t:
   for i in t:
    if i.isfile():p.writestr("assets/x-renpy/x-common/"+"/".join("x-"+part for part in i.name.lstrip("./").split("/")),t.extractfile(i).read())
 with zipfile.ZipFile(out/(version+".zip"),"w",zipfile.ZIP_DEFLATED) as p:
  p.writestr("private.mp3",private_with_common(private,common))
  p.writestr("plugin.zip",inner.getvalue())
  p.writestr("lib/librenpython.so",fetch_mine(libbase+lib,cache))
  if version=="7.8.4":p.writestr("lib/librencompat.so",fetch_mine(libbase+"librencompat.so",cache))
  p.writestr("version.txt",version)
 print(version,(out/(version+".zip")).stat().st_size)
def stage(version, cache, out):
 tag,digest=PINS[version]; name=f"renpy-{version}-plugin.zip"; src=cache/name
 if not src.exists():
  tmp=src.with_suffix(".part")
  with urllib.request.urlopen(f"https://github.com/Reset171/RenPlay/releases/download/{tag}/{name}") as r,tmp.open("wb") as w: shutil.copyfileobj(r,w)
  tmp.replace(src)
 if sha(src)!=digest: raise RuntimeError("checksum mismatch "+name)
 with zipfile.ZipFile(src) as z, tempfile.TemporaryDirectory() as td:
  td=pathlib.Path(td); inner=td/"plugin.zip"
  with zipfile.ZipFile(inner,"w",zipfile.ZIP_DEFLATED) as p:
   for i in z.infolist():
    if i.filename.startswith("assets/") and i.filename!="assets/private.mp3":
     p.writestr(i.filename,z.read(i))
   p.writestr("renplay-plugin.txt",z.read("renplay-plugin.txt"))
  with zipfile.ZipFile(out/(version+".zip"),"w",zipfile.ZIP_DEFLATED) as p:
   p.writestr("private.mp3",private_with_common(z.read("assets/private.mp3")))
   p.write(inner,"plugin.zip")
   p.writestr("lib/librenpython.so",z.read("jniLibs/arm64-v8a/librenpython.so"))
   p.writestr("version.txt",version)
 print(version,(out/(version+".zip")).stat().st_size)
if __name__=="__main__":
 ap=argparse.ArgumentParser();ap.add_argument("--cache",type=pathlib.Path,default=ROOT/"build/downloads-renpy");ap.add_argument("--mine-cache",type=pathlib.Path,default=ROOT/"build/downloads-mine");ap.add_argument("--official-cache",type=pathlib.Path,default=ROOT/"build/downloads-renpy-official");a=ap.parse_args()
 a.cache.mkdir(parents=True,exist_ok=True);out=ROOT/"build/renpy-native-assets/engines";out.mkdir(parents=True,exist_ok=True)
 for v in PINS: stage(v,a.cache,out)
 for v in LEGACY: stage_legacy(v,a.mine_cache,out)
 import subprocess, sys
 subprocess.run([sys.executable,str(ROOT/"tools/prepare-renpy-official.py"),"--cache",str(a.official_cache),"--out",str(out)],check=True)
 subprocess.run([sys.executable,str(ROOT/"tools/patch-renpy-translation.py"),"--assets",str(out)],check=True)
