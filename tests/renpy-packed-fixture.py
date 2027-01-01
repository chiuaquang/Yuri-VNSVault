"""Generate harmless Ren'Py-shaped AST and RPA data, never execute game Python."""
import pathlib, pickle, struct, sys, types, zlib, os, collections
root=pathlib.Path(sys.argv[1]);root.mkdir(parents=True,exist_ok=True)
renpy=types.ModuleType("renpy"); ast=types.ModuleType("renpy.ast");renpy.ast=ast
sys.modules["renpy"]=renpy;sys.modules["renpy.ast"]=ast
for name in ("Say","Translate","TranslateString","TranslateSay","Menu","Python","Label","Screen"):
 cls=type(name,(),{"__module__":"renpy.ast"});setattr(ast,name,cls)
def node(name,**kw):
 n=getattr(ast,name)();n.__dict__.update(kw);return n
# Ren'Py 7.6.3's screen-language nodes contain Python expression subclasses
# and dictionary/sequence properties. Exercise actual pickle NEWOBJ/REDUCE +
# SETITEM(S)/APPEND(S), rather than hand-written opcode strings.
sl2=types.ModuleType("renpy.sl2");slast=types.ModuleType("renpy.sl2.slast")
renpy.sl2=sl2;sl2.slast=slast
sys.modules["renpy.sl2"]=sl2;sys.modules["renpy.sl2.slast"]=slast
class PyExpr(str):
 __slots__=("filename","linenumber","py")
 def __new__(cls,s,filename,linenumber,py=2):
  self=str.__new__(cls,s);self.filename=filename;self.linenumber=linenumber;self.py=py;return self
 def __getnewargs__(self):return (str(self),self.filename,self.linenumber,self.py)
PyExpr.__module__="renpy.ast";ast.PyExpr=PyExpr
for name,base in (("SLScreen",object),("SLDisplayable",object),("CustomKeywords",dict),("CustomChildren",list)):
 setattr(slast,name,type(name,(base,),{"__module__":slast.__name__}))
def screen(filename,line,text):
 label=slast.SLDisplayable()
 label.location=(filename,line);label.name="textbutton"
 label.default_keywords=collections.OrderedDict([("style","button"),("unused","Never translate metadata.")])
 label.extra_keywords=slast.CustomKeywords({"color":"#ffffff","padding":(2,3)})
 label.other=collections.defaultdict(list, unused=["Never translate Python data."])
 label.positional=[PyExpr("_(u%r)"%text,filename,line)]
 body=slast.SLScreen();body.location=(filename,line-1);body.children=slast.CustomChildren([label]);body.keyword=[]
 return node("Screen",screen=body,linenumber=line-1)
def rpyc(nodes,protocol=2,legacy=False):
 packed=zlib.compress(pickle.dumps(({"version":5003000},nodes),protocol=protocol))
 if legacy:return packed
 start=10+24
 return b"RENPY RPC2"+struct.pack("<III",1,start,len(packed))+bytes(12)+packed
def archive(path, entries, protocol=2):
 key=0x23456789;head=b"RPA-3.0 "+b"0"*16+b" "+b"0"*8+b"\n"; data=bytearray(head);index={}
 for n,b in entries.items():
  prefix=b[:8]; offset=len(data);data.extend(b[8:]);index[n]=[(offset^key,(len(b)-8)^key,prefix)]
 offset=len(data);data[:len(head)]=("RPA-3.0 %016x %08x\n"%(offset,key)).encode()
 data.extend(zlib.compress(pickle.dumps(index,protocol=protocol)));path.write_bytes(data)
game=root/"game";game.mkdir(exist_ok=True)
base=[node("Say",what="The garden is open.",linenumber=42),
 node("Menu",items=[("Go outside", "dangerous_expression()",[node("Say",what="A second line.")])]),
 node("Translate",language=None,block=[node("Say",what="The original paragraph.")]),
 node("Python",code="This is executable code, not dialog."),
 node("Translate",language="french",block=[node("Say",what="Never use the foreign block.")])]
# Inert unknown REDUCE is handled without executing its function.
class NeverExecute:
 def __reduce__(self):
  return (os.system,("touch /tmp/yuri-pickle-should-never-execute",))
base.append(NeverExecute())
archive(game/"archive.rpa",{
 "chapters/script.rpyc":rpyc(base,2),
 "chapters/second.rpyc":rpyc([node("Say",what="Another compiled chapter.")],4,True),
 "screens/inventory.rpyc":rpyc([screen("screens/inventory.rpy",39,"Open inventory now."),node("Say",what="Dialogue after a custom screen.")],2),
 "screens/menu.rpyc":rpyc([screen("screens/menu.rpy",51,"Change the settings.")],4),
 "chapters/source.rpy":b'label scene:\n    "Archived source dialogue."\n',
 "tl/french/scene.rpyc":rpyc([node("Translate",language="french",identifier="same_id_conflict",block=[node("Say",what="Bonjour tout le monde.",who="hero",interact=True)]),node("TranslateString",language="french",old="The garden is open.",new="Le jardin est ouvert."),screen("tl/french/scene.rpy",63,"Afficher le menu.")],4),
 "tl/japanese/scene.rpyc":rpyc([node("TranslateSay",language="japanese",what="こんにちは世界！")],2),
 "tl/vietnamese/scene.rpyc":rpyc([node("TranslateSay",language="vietnamese",what="Bản dịch không được trộn.")],2),
 "images/cover.png":b"synthetic image", "../outside.rpy":b'"Outside path must be ignored."'
})
# Loose compiled file, including original non-Latin line.
(game/"loose.rpyc").write_bytes(rpyc([node("Say",what="A loose compiled statement."),node("Say",what="日本語だけの台詞です。")],4))
(game/"both.rpyc").write_bytes(rpyc([node("Say",what="Stale duplicate compiled dialogue.")],2))
(game/"both.rpy").write_text('label start:\n    "Prefer fresh source."\n',encoding="utf-8")

# A packed English source introduced after the baseline assertions. This
# recreates a switch from Auto to an explicitly selected compiled localization.
(root/"english-switch.fixture").write_bytes(rpyc([
 node("TranslateString",language="english",old="A hidden original line.",new="The English localized line."),
 node("TranslateString",language="english",old="이름",new="Name"),
 node("TranslateString",language="english",old="Rent",new="Rent"),
 node("TranslateString",language="english",old="internal_flag",new="Internal flag"),
 node("Translate",language="english",identifier="intro_safe_one",block=[node("Say",what="A saved English dialogue [name].",who="hero",interact=True)]),
 node("Translate",language="english",identifier="intro_safe_two",block=[node("Say",what="A saved English dialogue [name].",who="hero",interact=True)]),
 node("Translate",language="english",identifier="same_id_conflict",block=[node("Say",what="Different English dialogue.",who="hero",interact=True)]),
 node("Translate",language="english",identifier="complex_dialogue",block=[node("Python",code="dangerous_expression()"),node("Say",what="A dialogue with other commands.",who="hero",interact=True)])
],2))
