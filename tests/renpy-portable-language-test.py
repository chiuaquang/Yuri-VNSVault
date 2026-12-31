"""Execute only Yuri-generated plain-text activation code from the synthetic ZIP."""
import pathlib, sys, textwrap, types, zipfile
root=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(str(root/"auto-vi-patch.zip")) as archive:
    names=archive.namelist()
    assert any(p.startswith("game/tl/vietnamese/") for p in names)
    text=archive.read("game/zz_yuri_vietnamese_lang.rpy").decode("utf-8")
assert "init 999 python:" in text
body=textwrap.dedent(text.split("init 999 python:\n",1)[1])
calls=[]
def previous(value):
    calls.append(value)
    return "The garden is open." if value == "FROM_GAME_FILTER" else value
config=types.SimpleNamespace(language=None,replace_text=previous)
prefs=types.SimpleNamespace(language="english")
env={"config":config,"renpy":types.SimpleNamespace(game=types.SimpleNamespace(preferences=prefs))}
exec(compile(body,"synthetic-exported-language.rpy","exec"),env,env)
assert config.language=="vietnamese"
# Ren'Py 8's 00start resolves config.language before stored preferences.
prefs.language=config.language or prefs.language
assert config.replace_text("FROM_GAME_FILTER")=="Vườn đã mở cửa."
assert calls==["FROM_GAME_FILTER"]
assert config.replace_text("Unknown text [name]")=="Unknown text [name]"
prefs.language="english"
assert config.replace_text("The garden is open.")=="The garden is open."
with zipfile.ZipFile(str(root/"auto-fr-patch.zip")) as archive:
    fr=archive.read("game/zz_yuri_french_lang.rpy").decode("utf-8")
    assert 'config.language = u"french"' in fr and 'config.language = u"vietnamese"' not in fr
print("PASS portable native language ZIP: original filter, startup selection, exact text fallback, non-target language untouched")
