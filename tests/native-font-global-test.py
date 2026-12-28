#!/usr/bin/env python3
"""Ren'Py custom/inline fonts, image/icon preservation and live scale.

Uses the production hook entry point against the real get_font call contract
of Ren'Py 7/8. No commercial game code or Android native renderer is executed.
"""
import importlib.util
import pathlib
import sys
import tempfile
import types

class Bridge:
    path = ""
    scale = 100
    @classmethod
    def selectedFontPath(cls):
        return cls.path
    @classmethod
    def selectedFontScale(cls):
        return cls.scale
    @classmethod
    def isEnabled(cls):
        return False
    @classmethod
    def generation(cls):
        return 0

class Text:
    locked = False
    tokenized = False
    def __init__(self):
        self.dirty = False
        self.clears = 0
    def set_text(self, text, *args, **kwargs):
        self.text = list(text)
    def update(self):
        pass
    def kill_layout(self):
        self.clears += 1

renpy = types.ModuleType("renpy")
renpy.config = types.SimpleNamespace(periodic_callbacks=[], font_replacement_map={})
renpy.game = types.SimpleNamespace(context=lambda: types.SimpleNamespace(init_phase=False))
redraws = []
renpy.display = types.SimpleNamespace(render=types.SimpleNamespace(redraw=lambda obj, delay: redraws.append(obj)))
renpy.loader = types.SimpleNamespace(load=lambda name, *args, **kwargs: "native:" + name)
renpy.text = types.ModuleType("renpy.text")
renpy.store = types.SimpleNamespace()
font = types.ModuleType("renpy.text.font")
textmod = types.ModuleType("renpy.text.text")
textmod.Text = Text
font.image_fonts = {}
font.image_font_names = set()
font.get_font = lambda fn, *a, **k: (fn, a, k)
textmod.get_font = font.get_font
renpy.text.font, renpy.text.text = font, textmod
for module in (renpy, renpy.text, font, textmod):
    sys.modules[module.__name__] = module
jnius = types.ModuleType("jnius")
jnius.autoclass = lambda _: Bridge
sys.modules["jnius"] = jnius
path = pathlib.Path(__file__).resolve().parents[1] / "renpy-plugin/runtime/yuri_native_translation.py"
spec = importlib.util.spec_from_file_location("yuri_font_hook", path)
hook = importlib.util.module_from_spec(spec)
spec.loader.exec_module(hook)
hook.init()

# Dummy names represent Ren'Py's resolved per-segment family for custom
# screens, inline {font=...} spans, font aliases and FontGroup ranges.
families = ("gui/dialogue.ttf", "custom/warning-title.otf", "fonts/inline-font.ttf",
            "fonts/nameplate.ttf", "fonts/first-range.ttc", "second-range.otc")
icons = ("ui/icons.ttf", "FontAwesome-Regular.otf", "MaterialIcons-Regular.ttf",
         "NotoColorEmoji.ttf", "Wingdings.ttf", "NotoSansSymbols2-Regular.ttf")
assert all(font.get_font(name, 24)[0] == name for name in families)
assert font.get_font("images/special", 24)[0] == "images/special"
active = Text()
active.set_text(["Tiếng Việt đầy đủ dấu"])
with tempfile.TemporaryDirectory() as folder:
    chosen = pathlib.Path(folder) / ("YuriSelected-" + "a" * 64 + ".ttf")
    chosen.write_bytes(b"selected fixture")
    Bridge.path = str(chosen)
    hook._poll_selected_font(True)
    assert active.clears == 1 and redraws == [active] and active.dirty
    for name in families:
        # Same-family names resolved by distinct styles and tags cannot bypass.
        assert font.get_font(name, 24)[0:2] == (chosen.name, (24,))
        assert font.get_font(name, 24)[0] == chosen.name
    assert textmod.get_font(families[1], 24)[0] == chosen.name
    assert all(font.get_font(name, 24)[0] == name for name in icons)
    font.image_fonts[("bitmap-title.ttf", 24, False, False)] = object()
    font.image_font_names.add("bitmap-other.otf")
    assert font.get_font("bitmap-title.ttf", 24, False, False)[0] == "bitmap-title.ttf"
    assert font.get_font("bitmap-other.otf", 25, False, False)[0] == "bitmap-other.otf"
    renpy.config.font_replacement_map[("alias", False, False)] = ("warning.ttf", False, False)
    assert font.get_font("alias", 24)[0] == chosen.name
    renpy.config.font_replacement_map[("another.ttf", False, False)] = ("icons.ttf", False, False)
    assert font.get_font("another.ttf", 24)[0] == "another.ttf"
    with renpy.loader.load(chosen.name) as file:
        assert file.read() == b"selected fixture"
    assert renpy.loader.load("image.png") == "native:image.png"

    # A game's inline size, emphasis, outline, anti-aliasing and shaper options
    # remain relative to the same original style. Variable instance and axis
    # information are font-specific and intentionally not sent to a static font.
    Bridge.scale = 125
    hook._poll_selected_font(True)
    assert active.clears == 2 and redraws == [active, active]
    args = (20, True, False, 2, True, False, True, 1.0, "harfbuzz", "Condensed", {"wght": 650})
    fn, passed, kw = font.get_font("custom-variable.ttf", *args)
    assert fn == chosen.name and passed[0] == 25 and passed[1:9] == args[1:9]
    assert passed[9:] == (None, None) and kw == {}
    fn, passed, kw = font.get_font("custom-variable.ttf", size=20, bold=True, instance="Wide", axis={"wght": 400})
    assert fn == chosen.name and passed == () and kw == {"size": 25, "bold": True, "instance": None, "axis": None}
    assert font.get_font("icons.ttf", 20)[:2] == ("icons.ttf", (20,))
    assert font.get_font("bitmap-title.ttf", 24, False, False)[:2] == ("bitmap-title.ttf", (24, False, False))
    hook._poll_selected_font(True)
    assert active.clears == 2

    # Restoring the original style is independent of the user's current scale.
    Bridge.path = ""
    hook._poll_selected_font(True)
    assert active.clears == 3 and font.get_font("custom-variable.ttf", *args) == ("custom-variable.ttf", (25,) + args[1:], {})
    Bridge.scale = 100
    hook._poll_selected_font(True)
    assert active.clears == 4 and font.get_font("custom-variable.ttf", *args) == ("custom-variable.ttf", args, {})
    assert active.text == ["Tiếng Việt đầy đủ dấu"]
print("PASS global Ren'Py text font families, custom/inline aliases, bitmap/image/Icon/emoji protection, live relative scale, original opt-out and one-time relayout")
