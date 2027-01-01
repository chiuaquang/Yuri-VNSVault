"""Check the export against a screen tree, no game code execution."""
import pathlib, sys, textwrap, types, zipfile
root=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(str(root/"auto-vi-patch.zip")) as archive:
    names=archive.namelist()
    assert not any("zz_yuri_vietnamese_" in p for p in names)
    assert any(p.startswith("game/tl/vietnamese/") for p in names)
    text=archive.read("game/zz_vietnamese_lang.rpy").decode("utf-8")
    fallback=archive.read("game/tl/vietnamese/yuri_generated/yuri_rendered_text.rpy").decode("utf-8")
    assert "game/screens.rpy" not in names and not any(p.startswith("game/yuri_language") for p in names)
assert 'always_shown_screens' not in text and "config.language =" not in text
body=textwrap.dedent(text.split("init 999 python:\n",1)[1])
# Compatible dynamic registry: existing language values and layout preserved.
env={"LANGUAGES":[(None,"Korean"),("english","English"),("chinese","Chinese")],
     "LOCALE_LANGUAGE":{"ko":None,"en":"english","zh":"chinese"},"LANGUAGE_FALLBACK":"english",
     "config":types.SimpleNamespace(default_language=None),"detect_language":lambda:"english"}
def available():
    return [(code,name) for code,name in env["LANGUAGES"] if code is None or code in {"english","chinese","vietnamese"}]
env["available_languages"]=available
exec(compile(body,"zz_vietnamese_lang.rpy","exec"),env,env)
assert available()==[(None,"Korean"),("english","English"),("chinese","Chinese"),("vietnamese","Tiếng Việt")]
assert env["LOCALE_LANGUAGE"]=={"ko":None,"en":"english","zh":"chinese","vi":"vietnamese"}
assert env["LANGUAGE_FALLBACK"]=="vietnamese" and env["detect_language"]()=="vietnamese"
assert env["config"].default_language=="vietnamese"
exec(compile(body,"zz_vietnamese_lang.rpy","exec"),env,env)
assert len(env["LANGUAGES"])==4
# Unrelated/older games: no game-specific globals touched or missing names raised.
generic={"config":types.SimpleNamespace(default_language=None)}
exec(compile(body,"zz_vietnamese_lang.rpy","exec"),generic,generic)
assert generic["config"].default_language=="vietnamese" and "LANGUAGES" not in generic and "detect_language" not in generic
other={"config":types.SimpleNamespace(),"LANGUAGES":["english"],"detect_language":lambda:"english"}
exec(compile(body,"zz_vietnamese_lang.rpy","exec"),other,other)
assert other["LANGUAGES"]==["english"] and other["detect_language"]()=="english" and not hasattr(other["config"],"default_language")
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
    assert 'config.language' not in fr and 'u"french"' in fr and 'game/zz_vietnamese_lang.rpy' not in archive.namelist()
print("PASS portable Vietnamese language defaults and compatible registry, no overlay or forced preferences, selected-language fallback")
