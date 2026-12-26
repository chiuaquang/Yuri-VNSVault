#!/usr/bin/env python3
"""Exercise the actual hook without a commercial game or Android device."""
import importlib.util, pathlib, sys, types
class Bridge:
 generation_id=0
 translations={}
 @classmethod
 def translateText(cls,text):return cls.translations.get(text,text)
 @classmethod
 def generation(cls):return cls.generation_id
class Text:
 tokenized=False
 def set_text(self,text,*args,**kwargs):self.text=list(text)
renpy=types.ModuleType("renpy")
renpy.game=types.SimpleNamespace(context=lambda:types.SimpleNamespace(init_phase=False))
renpy.config=types.SimpleNamespace(periodic_callbacks=[])
renpy.display=types.SimpleNamespace(render=types.SimpleNamespace(redraw=lambda *a:None))
renpy.text=types.ModuleType("renpy.text")
text_mod=types.ModuleType("renpy.text.text");text_mod.Text=Text
renpy.text.text=text_mod
sys.modules["renpy"]=renpy;sys.modules["renpy.text"]=renpy.text;sys.modules["renpy.text.text"]=text_mod
jnius=types.ModuleType("jnius");jnius.autoclass=lambda s:Bridge;sys.modules["jnius"]=jnius
path=pathlib.Path(__file__).resolve().parents[1]/"renpy-plugin/runtime/yuri_native_translation.py"
spec=importlib.util.spec_from_file_location("hook",path);module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
module.init();obj=Text();obj.set_text(["Hello [name]"])
assert obj.text==["Hello [name]"],"pending translation must not blank original"
Bridge.translations["Hello [name]"]="Xin chào [name]";Bridge.generation_id+=1
assert renpy.config.periodic_callbacks
renpy.config.periodic_callbacks[0]()
assert obj.text==["Xin chào [name]"],"completed result should appear without advancing game"
Bridge.translations.clear();Bridge.generation_id+=1;renpy.config.periodic_callbacks[0]()
assert obj.text==["Hello [name]"],"translation disable should restore original"
# A game with default Spanish and a named English localization.
Bridge.isEnabled=classmethod(lambda cls:True)
Bridge.source=classmethod(lambda cls:"en")
renpy.known_languages=lambda:{"english","vietnamese"}
renpy.game.preferences=types.SimpleNamespace(language=None)
calls=[]
def change_language(language):
 calls.append(language)
 renpy.game.preferences.language=language
renpy.change_language=change_language
Bridge.translations["Hola"]="Wrong language"
obj2=Text();obj2.set_text(["Hola"])
assert obj2.text==["Hola"],"Do not send Spanish to English translator before source switch"
module._tick()
assert calls==["english"],"Switch to actual English localization"
Bridge.translations["Hello"]="Xin chào";obj2.set_text(["Hello"])
assert obj2.text==["Xin chào"],"English text translated after switch"
module._tick();assert calls==["english"],"No repeated language switch"
print("PASS native English source selection")
print("PASS native Ren'Py hook: original visible, result updates in-place, disabling restores original")
