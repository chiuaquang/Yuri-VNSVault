#!/usr/bin/env python3
"""Install the offline translation hook into the packaged engine, never a game."""
import argparse, io, pathlib, tarfile, zipfile
ROOT=pathlib.Path(__file__).resolve().parents[1]
HOOK=(ROOT/"renpy-plugin/runtime/yuri_native_translation.py").read_bytes()
LEGACY={"7.3.5","7.4.11","7.8.4","8.0.3","7.5.3","7.6.3","7.7.1","7.7.3","7.8.7","8.3.3","8.3.4","8.5.0"}
BOOT='''    # Yuri translation: install only after Ren'Py has imported its own modules.
    try:
        _yuri_import_all = renpy.import_all
        def _yuri_after_import_all(*args, **kwargs):
            result = _yuri_import_all(*args, **kwargs)
            try:
                from renpy import yuri_native_translation
                yuri_native_translation.init()
            except Exception as _yuri_error:
                print("Yuri translation unavailable:", _yuri_error)
            return result
        renpy.import_all = _yuri_after_import_all
    except Exception:
        pass
'''
def patch_private(data,legacy):
 out=io.BytesIO()
 with tarfile.open(fileobj=io.BytesIO(data),mode="r:gz") as src,tarfile.open(fileobj=out,mode="w:gz") as dst:
  for item in src:
   path=item.name.lstrip("./")
   if path == "renpy/common/99_yuri_native_translation.rpy":continue
   if path in ("renpy/renplay_translator.py","renpy/renplay_translator.pyc","renpy/renplay_translator.pyo","renpy/yuri_native_translation.py","renpy/yuri_native_translation.pyc","renpy/yuri_native_translation.pyo"):continue
   if item.isfile():
    raw=src.extractfile(item).read()
    if legacy and path=="main.py":
     s=raw.decode("utf-8");anchor="    renpy.bootstrap.bootstrap(renpy_base)"
     if "Yuri translation: install" not in s:
      if s.count(anchor)!=1:raise RuntimeError("legacy bootstrap anchor not found")
      s=s.replace(anchor,BOOT+anchor)
     raw=s.encode("utf-8")
    item.size=len(raw);dst.addfile(item,io.BytesIO(raw))
   elif item.isdir():dst.addfile(item)
   else:raise RuntimeError("Unexpected entry "+item.name)
  name="renpy/yuri_native_translation.py" if legacy else "renpy/renplay_translator.py"
  item=tarfile.TarInfo(name);item.mode=0o644;item.size=len(HOOK);dst.addfile(item,io.BytesIO(HOOK))
  if legacy:
   overlay=b"init -1 python:\n    try:\n        from renpy import yuri_native_translation\n        yuri_native_translation.init()\n    except Exception:\n        pass\n"
   item=tarfile.TarInfo("renpy/common/99_yuri_native_translation.rpy");item.mode=0o644;item.size=len(overlay);dst.addfile(item,io.BytesIO(overlay))
 return out.getvalue()
def patch(root):
 for path in sorted(root.glob("*.zip")):
  legacy=path.stem in LEGACY;tmp=path.with_suffix(".tmp")
  with zipfile.ZipFile(path) as src,zipfile.ZipFile(tmp,"w",zipfile.ZIP_DEFLATED) as dst:
   for i in src.infolist():
    if i.filename=="yuri-live-v1":continue
    data=src.read(i)
    if i.filename=="private.mp3":data=patch_private(data,legacy)
    dst.writestr(i.filename,data)
   dst.writestr("yuri-live-v1","native offline translation")
  tmp.replace(path)
  print("Patched",path.name,flush=True)
if __name__=="__main__":
 p=argparse.ArgumentParser();p.add_argument("--assets",type=pathlib.Path,default=ROOT/"build/renpy-native-assets/engines");a=p.parse_args();patch(a.assets)
