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
 start=None
 end=None
 locked=False
 def set_text(self,text,*args,**kwargs):
  if self.locked:return False
  self.text=list(text)
 def update(self):
  # Match real Ren'Py 7/8 Text.update layout slicing; source offsets are
  # supplied by the game's dialogue controller and must remain unchanged.
  self.visible=self.text[0] if self.start is None else self.text[0][self.start:self.end]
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
# A foreign localization is only selected for its explicit source. Auto and
# missing selected language both return to Ren'Py base instead of a random tl.
renpy.known_languages=lambda:{"english","french","vietnamese"}
Bridge.source=classmethod(lambda cls:"fr");module._tick();assert calls[-1]=="french"
Bridge.source=classmethod(lambda cls:"auto");module._tick();assert calls[-1] is None
renpy.game.preferences.language="french";Bridge.source=classmethod(lambda cls:"ja")
module._tick();assert calls[-1] is None
Bridge.source=classmethod(lambda cls:"en");module._tick()
assert calls[-1]=="english"
print("PASS explicit foreign source and auto/base source")
print("PASS native English source selection")
print("PASS native Ren'Py hook: original visible, result updates in-place, disabling restores original")

# Full late result must not be sliced at source length.
dialogue=Text()
dialogue.set_text(["Hello!"])
dialogue.start=0;dialogue.end=6
dialogue.update();assert dialogue.visible=="Hello!"
Bridge.translations["Hello!"]="Xin chào bạn!"
Bridge.generation_id+=1;module._tick()
dialogue.update()
assert dialogue.visible=="Xin chào bạn!" and dialogue.end==6, "layout uses mapped end only, game cursor stays source"
# Exact cached string is immediately usable, even when controller sets its
# offsets after set_text. Pause markers map to the same tag in translation.
page=Text()
source="Hello{w}Bye"
target="Xin chào{w}Tạm biệt"
Bridge.translations[source]=target
page.set_text([source]);page.start=0;page.end=5
page.update()
assert page.visible=="Xin chào" and page.end==5
page.start=8;page.end=len(source);page.update()
assert page.visible=="Tạm biệt" and page.start==8 and page.end==len(source)
# Unknown custom offsets cannot safely be guessed. Keep exact source slice.
page.start=1;page.end=3;page.update()
assert page.visible=="el" and page.text==[target]
# A locked Text.set_text does not change observation/original text.
page.locked=True;page.set_text(["Other"])
assert module._observed[page]==[source]
# No generation event from model/queue becoming ready: periodically retry.
retry=Text();retry.set_text(["Wait"])
Bridge.translations["Wait"]="Chờ nhé"
module._last_retry=0
module._tick()
assert retry.text==["Chờ nhé"]
print("PASS late and already-saved Ren'Py full dialogue layout, pause boundaries, safe custom offset fallback, retry")
# Stored template lookup without re-evaluating game code/variables.
Bridge.lookupSaved=classmethod(lambda cls, text:cls.translations.get(text))
class SubstitutedText(Text):
 def set_template(self, raw, evaluated):
  self.text_parameter=[raw]
  self.set_text([evaluated])
Bridge.translations["Hello [name]!"]="Xin chào [name]!"
template=SubstitutedText();template.set_template("Hello [name]!","Hello Alice!")
assert template.text==["Xin chào Alice!"]
late=SubstitutedText();late.set_template("Welcome [name]!","Welcome Alice!")
Bridge.translations["Welcome [name]!"]="Chào mừng [name]!"
Bridge.generation_id+=1;module._tick()
assert late.text==["Chào mừng Alice!"]
assert module._saved_template("[a][b]", "AB") is None
# Actual old-substitutions path: the raw dictionary contains %% but
# the displayable only receives %. The stored value must appear immediately.
raw_percent="People spend 80%% of their time for the other 20%%."
Bridge.translations[raw_percent]="Mọi người dành 80%% thời gian cho 20%% còn lại."
percent=SubstitutedText();percent.set_template(raw_percent, raw_percent.replace("%%","%"))
assert percent.text==["Mọi người dành 80% thời gian cho 20% còn lại."]
Bridge.translations["Hello [name], 80%% done."]="Xin chào [name], đã xong 80%%."
percent.set_template("Hello [name], 80%% done.","Hello 50%% club, 80% done.")
assert percent.text==["Xin chào 50%% club, đã xong 80%."], "do not unescape inserted values"
assert module._saved_template(raw_percent, "People spend 81% of their time for the other 20%.") is None
print("PASS reviewed interpolation template applied without evaluating game variables or invoking provider")

# Actual screen/history-like paths: a deferred Text constructor, direct text
# update, multiple strings, and set_text invoking update internally. Test no
# repeated translation/capture of the replacement on layout redraw.
recorded=[]
Bridge.captureOriginal=classmethod(lambda cls,text:recorded.append(text))
Bridge.translations.clear()
Bridge.translations["Hello from the library."]="Xin chào từ thư viện."
Bridge.translations["First paragraph.\nSecond paragraph."]="Đoạn đầu tiên.\nĐoạn thứ hai."
Bridge.translations["Another history line."]="Một dòng lịch sử khác."
history=Text();history.set_text(["Hello from the library."],update=False)
assert history.text==["Xin chào từ thư viện."], "deferred Text must map before layout"
assert "Hello from the library." in recorded
history2=Text();history2.text=["Hello from the library."];history2.update()
assert history2.visible=="Xin chào từ thư viện.", "direct history screen update uses saved translation"
history2.text=["Another history line."];history2.update()
assert history2.visible=="Một dòng lịch sử khác.", "custom history rows replaced directly"
paragraph=Text();paragraph.set_text(["First paragraph.","Second paragraph."])
assert paragraph.text==["Đoạn đầu tiên.","Đoạn thứ hai."]
orig=module._original
def real_set_text(self,text,*args,**kwargs):
 result=orig(self,text,*args,**kwargs)
 self.update()
 return result
module._original=real_set_text
recorded.clear();inner=Text();inner.set_text(["Hello from the library."])
assert inner.text==["Xin chào từ thư viện."] and recorded==["Hello from the library."], "no recursive mapping/capture when engine set_text calls update"
inner.update();assert recorded==["Hello from the library."]
module._original=orig
# Runtime-discovered lines are captured even with no existing dictionary row.
missing=Text();missing.set_text(["A missing dialogue line from a custom screen."])
assert "A missing dialogue line from a custom screen." in recorded
print("PASS display history/direct and deferred updates, complete split paragraph, source-only runtime capture")

# Font hook exercises actual get_font/loader entry points without a game.
import tempfile
font_mod=types.ModuleType("renpy.text.font")
calls=[]
font_mod.get_font=lambda fn,*a,**kw:(calls.append(fn),fn)[1]
renpy.text.font=font_mod
sys.modules["renpy.text.font"]=font_mod
renpy.loader=types.SimpleNamespace(load=lambda filename,*a,**kw:"native:"+filename)
renpy.store=types.SimpleNamespace(gui=types.SimpleNamespace(text_font="dialogue.ttf"),style=types.SimpleNamespace())
with tempfile.TemporaryDirectory() as folder:
 chosen=pathlib.Path(folder)/("YuriSelected-"+("a"*64)+".ttf")
 replacement=pathlib.Path(folder)/("YuriSelected-"+("b"*64)+".otf")
 chosen.write_bytes(b"selected font fixture")
 replacement.write_bytes(b"replacement font fixture")
 Bridge.font_path=""
 Bridge.selectedFontPath=classmethod(lambda cls:cls.font_path)
 # The original font at launch must still install hooks and accept changes.
 module._install_selected_font()
 assert font_mod.get_font("dialogue.ttf",24)=="dialogue.ttf"
 assert renpy.loader.load("images/title.png")=="native:images/title.png"
 active=Text();active.set_text(["Font test"]);lifecycle=[]
 active.kill_layout=lambda:lifecycle.append("invalidate")
 renpy.display.render.redraw=lambda obj,delay:lifecycle.append("redraw") if obj is active else None
 active.dirty=False
 Bridge.isEnabled=classmethod(lambda cls:False)  # changing fonts is independent of translation
 Bridge.font_path=str(chosen);module._font_last_poll=0;module._tick()
 assert font_mod.get_font("dialogue.ttf",24)==chosen.name
 assert font_mod.get_font("icons.ttf",18)=="icons.ttf"
 assert active.dirty and lifecycle==["invalidate","redraw"], "refresh current text without advancing script"
 with renpy.loader.load(chosen.name,directory="fonts") as font:
  assert font.read()==b"selected font fixture"
 assert renpy.loader.load("images/title.png")=="native:images/title.png"
 # Preserve a registered image-font even if its logical name matches GUI font.
 font_mod.image_fonts={("dialogue.ttf",24,False,False):object()}
 assert font_mod.get_font("dialogue.ttf",24,False,False)=="dialogue.ttf"
 font_mod.image_fonts.clear()
 group=object();assert font_mod.get_font(group,24) is group
 # Disable translations and explicitly clear translation observation. Font
 # tracking must persist across ticks; new dialogue must also use this font.
 module._observed.clear();module._raw_observed.clear();module._applied.clear()
 fresh=Text();fresh.set_text(["Fresh text with translation off"])
 fresh.update()
 assert font_mod.get_font("dialogue.ttf",24)==chosen.name
 fresh_invalidated=[];fresh.kill_layout=lambda:fresh_invalidated.append(True)
 Bridge.font_path=str(replacement);module._font_last_poll=0;module._tick()
 assert fresh_invalidated==[True]
 assert font_mod.get_font("dialogue.ttf",24)==replacement.name
 assert len(lifecycle)==4
 with renpy.loader.load(replacement.name) as font:assert font.read()==b"replacement font fixture"
 # An invalid path cannot poison the currently selected font or loader.
 Bridge.font_path=str(pathlib.Path(folder)/"unsafe.ttf");module._font_last_poll=0;module._tick()
 assert font_mod.get_font("dialogue.ttf",24)==replacement.name
 assert renpy.loader.load("unsafe.ttf")=="native:unsafe.ttf" and len(lifecycle)==4
 Bridge.font_path="";module._font_last_poll=0;module._tick()
 assert font_mod.get_font("dialogue.ttf",24)=="dialogue.ttf" and len(lifecycle)==6
 # No repeated invalidation without another real selection.
 module._font_last_poll=0;module._tick();assert len(lifecycle)==6
print("PASS live Ren’Py font change (translation disabled too), current text relayout, restore original, image/Icon fonts and assets preserved")

# Directly exercise actual hook entry and upstream load/onetime_init boundary.
import os
renpy.android=True
renpy.gl2=types.ModuleType("renpy.gl2");sys.modules["renpy.gl2"]=renpy.gl2
model=types.ModuleType("renpy.gl2.live2dmodel");live2d=types.ModuleType("renpy.gl2.live2d")
renpy.gl2.live2dmodel=model;renpy.gl2.live2d=live2d
sys.modules["renpy.gl2.live2dmodel"]=model;sys.modules["renpy.gl2.live2d"]=live2d
core_calls=[];native_result=[True]
def native_load(name):
 core_calls.append(name);return native_result[0]
model.load=native_load
live2d.did_onetime_init=False
def native_init():
 if live2d.did_onetime_init:return
 # Emulate Python 3 8.5 behavior: internally swallows/annotates load error.
 try:
  if not model.load(b"libLive2DCubismCore.so"):raise RuntimeError("not loaded")
 except Exception:pass
 live2d.did_onetime_init=True
live2d.onetime_init=native_init
module.init()
assert module._live2d_core_hook and not core_calls, "Installing hook must not eagerly load Core"
os.environ["YURI_CUBISM_CORE"]=""
os.environ["YURI_CUBISM_ERROR"]="Missing official SDK"
try:
 live2d.onetime_init()
 raise AssertionError("Missing Core silently accepted")
except RuntimeError as e:assert "Missing official SDK" in str(e)
assert not live2d.did_onetime_init and not core_calls
with tempfile.TemporaryDirectory() as d:
 core=pathlib.Path(d)/"live2d-core"/"legacy"/"libLive2DCubismCore.so"
 core.parent.mkdir(parents=True);core.write_bytes(b"synthetic fixture, never loaded as code")
 os.environ["YURI_CUBISM_CORE"]=str(core)
 native_result[0]=False
 try:
  live2d.onetime_init()
  raise AssertionError("Native loader failure silently accepted")
 except RuntimeError as e:assert "Yuri Live2D" in str(e)
 assert not live2d.did_onetime_init and core_calls[-1]==os.fsencode(core)
 native_result[0]=True;live2d.onetime_init()
 assert live2d.did_onetime_init and core_calls[-1]==os.fsencode(core)
 # Legacy Python 2 requested library string form is preserved for the mock.
 assert model.load("libLive2DCubismCore.so") and core_calls[-1]==str(core)
 assert model.load("other-library.so") and core_calls[-1]=="other-library.so"
 # A game-local or foreign path cannot become the trusted private core.
 os.environ["YURI_CUBISM_CORE"]=str(pathlib.Path(d)/"foreign"/"libLive2DCubismCore.so")
 try:
  model.load(b"libLive2DCubismCore.so")
  raise AssertionError("Untrusted Core path silently accepted")
 except RuntimeError:pass
os.environ.pop("YURI_CUBISM_CORE",None);os.environ.pop("YURI_CUBISM_ERROR",None)
print("PASS Live2D lazy missing diagnostic, actual native loader absolute private path, modern swallowed errors, Python2 string form, other libraries untouched")
