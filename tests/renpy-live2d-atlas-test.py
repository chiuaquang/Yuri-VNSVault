#!/usr/bin/env python3
"""Verify the narrow 7.6.3 Live2D backport, without executing a game."""
import ast
import importlib.util
import io
import pathlib
import tarfile
import types

path=pathlib.Path(__file__).resolve().parents[1]/"tools/patch-renpy-translation.py"
spec=importlib.util.spec_from_file_location("patch",path)
patch=importlib.util.module_from_spec(spec);spec.loader.exec_module(patch)
# Match the exact official upstream code anchors, without needing its bundled
# sample games or downloading an SDK at test time.
fixture=b"""class Live2DCommon(object):
    def setup(self, i):
        self.textures.append(renpy.easy.displayable(self.base + i))

def frame(common, width, height, st, at):
    textures = [ renpy.display.render.render(d, width, height, st, at) for d in common.textures ]
    return textures
"""
source=patch.patch_live2d_atlas(fixture)
assert patch.patch_live2d_atlas(source)==source
tree=ast.parse(source)
class ImageBase:
    def __init__(self,*args,**kwargs):
        self.identity=args
        self.optimize_bounds=kwargs.get("optimize_bounds",True)
    def get_hash(self):return 42
    def load(self):return "image-pixels"
    def predict_files(self):return ["atlas.png"]
class Cache:
    calls=[]
    failed=False
    def get(self,image,texture=False):
        self.calls.append((image,texture))
        assert texture and not image.optimize_bounds
        if self.failed:raise RuntimeError("context lost")
        return "GPU-texture"
class Render:
    calls=[]
    def render(self,*args):
        self.calls.append(args);return "fallback-render"
cache=Cache();renderer=Render()
im=types.SimpleNamespace(ImageBase=ImageBase,cache=cache)
engine=types.SimpleNamespace(display=types.SimpleNamespace(im=im,render=renderer),easy=types.SimpleNamespace(displayable=lambda _:ImageBase()))
# Only compile the safe patch and minimal fixture, never a game script.
ns={"renpy":engine};exec(compile(tree,"fixture","exec"),ns)
common=ns["Live2DCommon"]();common.textures=[];common.base=""
common.setup("atlas")
assert isinstance(common.textures[0],ImageBase) and not common.textures[0].optimize_bounds
assert common.textures[0].load()=="image-pixels" and common.textures[0].get_hash()==42
for _ in range(600):
    assert ns["frame"](common,1920,1080,0,0)==["GPU-texture"]
assert len(cache.calls)==600 and not renderer.calls
cache.failed=True
assert ns["frame"](common,1920,1080,0,0)==["fallback-render"]
assert renderer.calls[-1][0] is common.textures[0]
dynamic=object();assert ns["_yuri_atlas"](dynamic) is dynamic
assert ns["_yuri_atlas_render"](dynamic,1920,1080,0,0)=="fallback-render"
print("PASS 600 atlas lookups use engine GPU texture cache; no extra image Render, dynamic/context-loss fallback retained")
raw=io.BytesIO()
with tarfile.open(fileobj=raw,mode="w:gz") as t:
    for name,data in (("renpy/gl2/live2d.py",fixture),("renpy/gl2/live2d.pyc",b"stale"),("main.py",b"    renpy.bootstrap.bootstrap(renpy_base)\n")):
        item=tarfile.TarInfo(name);item.size=len(data);t.addfile(item,io.BytesIO(data))
with tarfile.open(fileobj=io.BytesIO(patch.patch_private(raw.getvalue(),True,"7.6.3")),mode="r:gz") as t:
    assert "renpy/gl2/live2d.pyc" not in t.getnames()
    assert b"_yuri_atlas_render" in t.extractfile("renpy/gl2/live2d.py").read()
with tarfile.open(fileobj=io.BytesIO(patch.patch_private(raw.getvalue(),True,"7.7.1")),mode="r:gz") as t:
    assert t.extractfile("renpy/gl2/live2d.py").read()==fixture
print("PASS 7.6.3 only, stale bytecode removed; native newer engine preserved")
