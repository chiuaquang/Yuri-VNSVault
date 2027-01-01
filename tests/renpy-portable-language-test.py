"""Check the export against a screen tree, no game code execution."""
import pathlib, sys, textwrap, types, zipfile
root=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(str(root/"auto-vi-patch.zip")) as archive:
    names=archive.namelist()
    assert not any("zz_yuri_vietnamese_" in p for p in names)
    assert any(p.startswith("game/tl/vietnamese/") for p in names)
    text=archive.read("game/yuri_language/screens.rpy").decode("utf-8")
    fallback=archive.read("game/tl/vietnamese/yuri_generated/yuri_rendered_text.rpy").decode("utf-8")
assert 'textbutton "Tiếng Việt" action Language("vietnamese")' in text
assert 'always_shown_screens' not in text and "config.language" not in text
class Node:
    def __init__(self, name="", children=(), keyword=()):
        # Original SL2 copy preserves the node as a native displayable.
        self.name=name; self.children=list(children); self.keyword=list(keyword)
    def copy(self, transclude): return type(self)(self.name,self.children,self.keyword)
class SLDisplayable(Node): pass
class SLFor(Node): pass
class SLUse(Node):
    def __init__(self,block): super().__init__();self.block=block
def button(action): return SLDisplayable("textbutton", keyword=[("action",action)])
template=Node(children=[button('Language("vietnamese")')])
existing=button('Language("english")')
loop=SLFor(children=[Node(),button("Language(lang_code)")])
row=SLDisplayable("hbox",children=[loop])
preferences=Node(children=[SLUse(Node(children=[row]))])
other=Node(children=[SLDisplayable("hbox",children=[existing])])
screenmod=types.ModuleType("renpy.display.screen")
screenmod.screens={("yuri_native_language_choice",None):types.SimpleNamespace(ast=template),("preferences",None):types.SimpleNamespace(ast=preferences),("other",None):types.SimpleNamespace(ast=other)}
display=types.ModuleType("renpy.display");display.screen=screenmod
sl2=types.ModuleType("renpy.sl2");sl2.slast=types.SimpleNamespace(SLDisplayable=SLDisplayable, SLFor=SLFor, SLUse=SLUse)
renpy=types.ModuleType("renpy");renpy.display=display;renpy.sl2=sl2
sys.modules.update({"renpy":renpy,"renpy.display":display,"renpy.display.screen":screenmod,"renpy.sl2":sl2})
body=textwrap.dedent(text.split("init 999 python:\n",1)[1])
env={};exec(compile(body,"generated-screens.rpy","exec"),env,env)
assert len(row.children)==2 and row.children[0] is loop and row.children[1].keyword==template.children[0].keyword
assert other.children[0].children==[existing]
env["_yuri_install_language_choice"]();assert len(row.children)==2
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
print("PASS native menu insertion into original dynamic language row, no overlay/startup force, selected-language fallback")
