#!/usr/bin/env python3
"""Synthetic Ren'Py Text entry points: bounded game-thread work and partial translations."""
import importlib.util
import pathlib
import sys
import types

class Bridge:
    translations = {}
    lookups = []
    requests = []
    version = 0
    review = 0
    enabled = True
    @classmethod
    def isEnabled(cls): return cls.enabled
    @classmethod
    def source(cls): return "en"
    @classmethod
    def lookupSaved(cls, text):
        cls.lookups.append(text)
        return cls.translations.get(text) if cls.enabled else None
    @classmethod
    def translateText(cls, text):
        cls.requests.append(("normal", text))
        return cls.translations.get(text, text) if cls.enabled else text
    @classmethod
    def translateTextPriority(cls, text):
        cls.requests.append(("priority", text))
        return cls.translations.get(text, text) if cls.enabled else text
    @classmethod
    def captureOriginal(cls, text): pass
    @classmethod
    def shouldRetryText(cls, text): return cls.enabled and any(c.isalpha() for c in text)
    @classmethod
    def generation(cls): return cls.version
    @classmethod
    def reviewRevision(cls): return cls.review
    @classmethod
    def selectedFontPath(cls): return ""

class Text:
    start = end = None
    locked = tokenized = False
    def set_text(self, text, *args, **kwargs):
        self.text = list(text)
    def update(self):
        self.visible = self.text[0] if self.start is None else self.text[0][self.start:self.end]

renpy=types.ModuleType("renpy")
renpy.game=types.SimpleNamespace(context=lambda:types.SimpleNamespace(init_phase=False),preferences=types.SimpleNamespace(language=None))
renpy.known_languages=lambda:set()
renpy.config=types.SimpleNamespace(periodic_callbacks=[])
renpy.display=types.SimpleNamespace(render=types.SimpleNamespace(redraw=lambda *a:None))
renpy.text=types.ModuleType("renpy.text")
tm=types.ModuleType("renpy.text.text")
tm.Text=Text
renpy.text.text=tm
sys.modules.update({"renpy":renpy,"renpy.text":renpy.text,"renpy.text.text":tm})
jnius=types.ModuleType("jnius")
jnius.autoclass=lambda name:Bridge if name.endswith("NativeTranslationBridge") else None
sys.modules["jnius"]=jnius
script=pathlib.Path(__file__).resolve().parents[1]/"renpy-plugin/runtime/yuri_native_translation.py"
spec=importlib.util.spec_from_file_location("hook",script)
hook=importlib.util.module_from_spec(spec);spec.loader.exec_module(hook);hook.init()

def step():
    hook._last_tick=0
    hook._tick()

def drain():
    step()
    for _ in range(1000):
        if not hook._refresh_queue:return
        step()
    raise AssertionError("refresh backlog did not drain")

settled=[]
for i in range(500):
    source="Existing row %d"%i
    Bridge.translations[source]="Đã dịch %d"%i
    obj=Text();obj.set_text([source])
    assert obj.text==[Bridge.translations[source]]
    settled.append(obj)
drain()
assert not hook._pending_text
pending=Text();pending.set_text(["Current new dialogue is a long sentence."])
assert pending.text==["Current new dialogue is a long sentence."]
assert Bridge.requests[-1][0]=="priority"
Bridge.lookups.clear();Bridge.requests.clear()
Bridge.translations[pending.text[0]]="Câu mới đã dịch."
Bridge.version+=1
step()
assert pending.text==["Câu mới đã dịch."] and len(Bridge.lookups)<=2 and not Bridge.requests
print("PASS provider completion checks one unresolved row, not 500 already translated Text objects")

# Native reviewed edit/enable/disable still updates all retained text in slices.
Bridge.translations["Existing row 0"]="Chỉnh bản dịch"
Bridge.version+=1;Bridge.review+=1;Bridge.lookups.clear()
step()
assert len(Bridge.lookups)<=24 and hook._refresh_queue, len(Bridge.lookups)
drain()
assert settled[0].text==["Chỉnh bản dịch"]
Bridge.enabled=False;Bridge.version+=1;Bridge.review+=1;drain()
assert settled[0].text==["Existing row 0"] and not hook._pending_text
Bridge.enabled=True;Bridge.version+=1;Bridge.review+=1;drain()
assert settled[0].text==["Chỉnh bản dịch"]
print("PASS reviewed changes are bounded per tick; edited and disabled text refreshed")

# A partially translated multi-line dialogue shows known rows before requesting missing rows.
Bridge.translations["Line one."]="Dòng một."
Bridge.translations["Line three."]="Dòng ba."
paragraph=Text();Bridge.requests.clear()
paragraph.set_text(["Line one.\r\nLine two.\nLine three."])
assert paragraph.text==["Dòng một.\r\nLine two.\nDòng ba."]
assert Bridge.requests==[("normal","Line two.")]
Bridge.translations["Line two."]="Dòng hai."
Bridge.version+=1;step()
assert paragraph.text==["Dòng một.\r\nDòng hai.\nDòng ba."]
print("PASS previously translated lines appear immediately; only missing line translated")

# User turns both assistance features off: fresh UI strings must never cross
# JNI for translation or capture when disabled.
Bridge.enabled=False;Bridge.version+=1;Bridge.review+=1;drain()
Bridge.lookups.clear();Bridge.requests.clear()
for i in range(1000):
    obj=Text();obj.set_text(["New unassisted node %d"%i]);obj.update()
assert not Bridge.lookups and not Bridge.requests
print("PASS 1000 unassisted Text nodes perform no translation JNI lookups")

# Explicit display and speed controls never force game preferences in default mode.
class Perf:
    selected=0
    cps=-1
    result=[]
    @classmethod
    def mode(cls):return cls.selected
    @classmethod
    def speed(cls):return cls.cps
    @classmethod
    def publishSample(cls,fps,renderer):cls.result.append((fps,renderer))
import time
hook._performance=Perf
prefs=renpy.game.preferences
prefs.gl_powersave=True;prefs.gl_framerate=None;prefs.text_cps=25
renpy.display.interface=types.SimpleNamespace(frame_times=[time.time()-.1,time.time()-.05,time.time()])
renpy.get_renderer_info=lambda:{"renderer":"gles2"}
def perf_tick():
    hook._perf_last_poll=0
    hook._performance_tick()
perf_tick()
assert prefs.gl_powersave and prefs.gl_framerate is None and prefs.text_cps==25
assert 19<Perf.result[-1][0]<21 and Perf.result[-1][1]=="gles2"
Perf.selected=1;Perf.cps=0;perf_tick()
assert not prefs.gl_powersave and prefs.gl_framerate==60 and prefs.text_cps==0
Perf.selected=2;Perf.cps=90;perf_tick()
assert prefs.gl_powersave and prefs.gl_framerate==30 and prefs.text_cps==90
Perf.selected=0;Perf.cps=-1;perf_tick()
assert prefs.gl_powersave and prefs.gl_framerate is None and prefs.text_cps==25
renpy.display.interface.frame_times=[];perf_tick()
assert Perf.result[-1][0]==0
print("PASS measured engine FPS, optional live speed/powersave controls and original preference restoration")
