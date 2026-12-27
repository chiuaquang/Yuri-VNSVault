"""Generate harmless Ren'Py-shaped AST and RPA data, never execute game Python."""
import pathlib, pickle, struct, sys, types, zlib, os
root=pathlib.Path(sys.argv[1]);root.mkdir(parents=True,exist_ok=True)
renpy=types.ModuleType("renpy"); ast=types.ModuleType("renpy.ast");renpy.ast=ast
sys.modules["renpy"]=renpy;sys.modules["renpy.ast"]=ast
for name in ("Say","Translate","TranslateString","TranslateSay","Menu","Python","Label"):
 cls=type(name,(),{"__module__":"renpy.ast"});setattr(ast,name,cls)
def node(name,**kw):
 n=getattr(ast,name)();n.__dict__.update(kw);return n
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
 "chapters/source.rpy":b'label scene:\n    "Archived source dialogue."\n',
 "tl/french/scene.rpyc":rpyc([node("Translate",language="french",block=[node("Say",what="Bonjour tout le monde.")]),node("TranslateString",language="french",old="The garden is open.",new="Le jardin est ouvert.")],4),
 "tl/japanese/scene.rpyc":rpyc([node("TranslateSay",language="japanese",what="こんにちは世界！")],2),
 "tl/vietnamese/scene.rpyc":rpyc([node("TranslateSay",language="vietnamese",what="Bản dịch không được trộn.")],2),
 "images/cover.png":b"synthetic image", "../outside.rpy":b'"Outside path must be ignored."'
})
# Loose compiled file, including original non-Latin line.
(game/"loose.rpyc").write_bytes(rpyc([node("Say",what="A loose compiled statement."),node("Say",what="日本語だけの台詞です。")],4))
(game/"both.rpyc").write_bytes(rpyc([node("Say",what="Stale duplicate compiled dialogue.")],2))
(game/"both.rpy").write_text('label start:\n    "Prefer fresh source."\n',encoding="utf-8")
