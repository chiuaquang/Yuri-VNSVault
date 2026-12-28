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
