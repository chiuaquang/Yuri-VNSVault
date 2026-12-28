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
# Ren'Py 7.7.1/8.2.1 use an untrimmed cached GPU texture for Live2D
# instead of building an image Render on every animation frame. Backport
# that narrow path to the official 7.6.3/8.1.3 engine whose Cache.get already
# supports texture=True. Upstream: renpy/renpy 1a30d4dd8eb5d0f21ac8550703439db05fde0cc8
# (MIT, Tom Rothamel; existing license header stays intact).
LIVE2D_ATLAS_SOURCE = """
# Yuri Live2D atlas cache (7.6.3)
_yuri_atlas_class = None

def _yuri_atlas(displayable):
    global _yuri_atlas_class
    im = renpy.display.im
    if not isinstance(displayable, im.ImageBase):
        return displayable
    if _yuri_atlas_class is None:
        class YuriAtlas(im.ImageBase):
            def __init__(self, source):
                super(YuriAtlas, self).__init__(source, optimize_bounds=False)
                self.source = source
            def get_hash(self):
                return self.source.get_hash()
            def load(self):
                return self.source.load()
            def predict_files(self):
                return self.source.predict_files()
        _yuri_atlas_class = YuriAtlas
    return _yuri_atlas_class(displayable)

def _yuri_atlas_render(d, width, height, st, at):
    if _yuri_atlas_class is not None and isinstance(d, _yuri_atlas_class):
        # The renderer's own cache tracks GPU context loss and eviction.
        # Never keep a texture object across frames outside its cache.
        try:
            texture = renpy.display.im.cache.get(d, texture=True)
            if texture is not None:
                return texture
        except Exception:
            pass
    return renpy.display.render.render(d, width, height, st, at)


"""

def patch_live2d_atlas(raw):
    s=raw.decode("utf-8")
    if "# Yuri Live2D atlas cache (7.6.3)" in s:
        return raw
    class_anchor="class Live2DCommon(object):"
    texture_anchor="self.textures.append(renpy.easy.displayable(self.base + i))"
    render_anchor="textures = [ renpy.display.render.render(d, width, height, st, at) for d in common.textures ]"
    if any(s.count(anchor)!=1 for anchor in (class_anchor,texture_anchor,render_anchor)):
        raise RuntimeError("Expected 7.6.3 Live2D source does not match")
    s=s.replace(class_anchor,LIVE2D_ATLAS_SOURCE+class_anchor)
    s=s.replace(texture_anchor,"self.textures.append(_yuri_atlas(renpy.easy.displayable(self.base + i)))")
    s=s.replace(render_anchor,"textures = [ _yuri_atlas_render(d, width, height, st, at) for d in common.textures ]")
    return s.encode("utf-8")

def patch_private(data,legacy,version=""):
 atlas=version=="7.6.3";atlas_patched=False
 out=io.BytesIO()
 with tarfile.open(fileobj=io.BytesIO(data),mode="r:gz") as src,tarfile.open(fileobj=out,mode="w:gz") as dst:
  for item in src:
   path=item.name.lstrip("./")
   if path == "renpy/common/99_yuri_native_translation.rpy":continue
   if atlas and path in ("renpy/gl2/live2d.pyc","renpy/gl2/live2d.pyo"):continue
   if path in ("renpy/renplay_translator.py","renpy/renplay_translator.pyc","renpy/renplay_translator.pyo","renpy/yuri_native_translation.py","renpy/yuri_native_translation.pyc","renpy/yuri_native_translation.pyo"):continue
   if item.isfile():
    raw=src.extractfile(item).read()
    if atlas and path=="renpy/gl2/live2d.py":
     raw=patch_live2d_atlas(raw);atlas_patched=True
    if legacy and path=="main.py":
     s=raw.decode("utf-8");anchor="    renpy.bootstrap.bootstrap(renpy_base)"
     if "Yuri translation: install" not in s:
      if s.count(anchor)!=1:raise RuntimeError("legacy bootstrap anchor not found")
      s=s.replace(anchor,BOOT+anchor)
     raw=s.encode("utf-8")
    item.size=len(raw);dst.addfile(item,io.BytesIO(raw))
   elif item.isdir():dst.addfile(item)
   else:raise RuntimeError("Unexpected entry "+item.name)
  if atlas and not atlas_patched:raise RuntimeError("Live2D source unavailable for "+version)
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
    if i.filename=="private.mp3":data=patch_private(data,legacy,path.stem)
    dst.writestr(i.filename,data)
   dst.writestr("yuri-live-v1","native offline translation")
  tmp.replace(path)
  print("Patched",path.name,flush=True)
if __name__=="__main__":
 p=argparse.ArgumentParser();p.add_argument("--assets",type=pathlib.Path,default=ROOT/"build/renpy-native-assets/engines");a=p.parse_args();patch(a.assets)
