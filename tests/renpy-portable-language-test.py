"""Check the export against a screen tree, no game code execution."""
import pathlib, sys, textwrap, types, zipfile
root=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(str(root/"auto-vi-patch.zip")) as archive:
    names=archive.namelist()
    assert not any("zz_yuri_vietnamese_" in p for p in names)
    assert any(p.startswith("game/tl/vietnamese/") for p in names)
    text=archive.read("game/screens.rpy").decode("utf-8")
    fallback=archive.read("game/tl/vietnamese/yuri_generated/yuri_rendered_text.rpy").decode("utf-8")
    assert not any(p.startswith("game/yuri_language") for p in names)
assert 'textbutton "Tiếng Việt" action Language("vietnamese")' in text
assert 'always_shown_screens' not in text and "config.language" not in text
assert text.replace('        textbutton "Tiếng Việt" action Language("vietnamese")\n','') == (root/"recovered-screens.fixture").read_text(encoding="utf-8")
renpy=types.ModuleType("renpy")
calls=[]
def previous(value):
    calls.append(value)
    return "The garden is open." if value == "FROM_GAME_FILTER" else value
config=types.SimpleNamespace(language=None,replace_text=previous)
prefs=types.SimpleNamespace(language="english")
renpy.game=types.SimpleNamespace(preferences=prefs)
env={"config":config,"renpy":renpy}
exec(compile(textwrap.dedent(fallback.split("init 999 python:\n",1)[1]),"rendered-fallback.rpy","exec"),env,env)
assert config.language is None and config.replace_text("The garden is open.")=="The garden is open."
prefs.language="vietnamese"
assert config.replace_text("FROM_GAME_FILTER")=="Vườn đã mở cửa."
assert config.replace_text("Unknown text [name]")=="Unknown text [name]"
with zipfile.ZipFile(str(root/"auto-fr-patch.zip")) as archive:
    fr=archive.read("game/tl/french/yuri_generated/yuri_rendered_text.rpy").decode("utf-8")
    assert 'config.language' not in fr and 'u"french"' in fr and 'game/yuri_language/screens.rpy' not in archive.namelist()
print("PASS original screen file with exactly one language button, no overlay/startup force, selected-language fallback")
