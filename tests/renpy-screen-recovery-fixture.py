"""Synthetic compiled menu, no game source or executed game code."""
import pathlib, sys, types, pickle, struct, zlib, os
root=pathlib.Path(sys.argv[1])
def mod(name):
    if name in sys.modules:return sys.modules[name]
    m=types.ModuleType(name);sys.modules[name]=m
    if "." in name:
        parent,child=name.rsplit(".",1);setattr(mod(parent),child,m)
    return m
def cls(module,name):
    m=mod(module); t=type(name,(),{"__module__":module});setattr(m,name,t);return t
def node(t,**kw):
    v=t();v.__dict__.update(kw);return v
sl="renpy.sl2.slast"
screencls=cls(sl,"SLScreen");display=cls(sl,"SLDisplayable")
astscreen=cls("renpy.ast","Screen");init=cls("renpy.ast","Init")
mb=cls("renpy.display.layout","MultiBox");button=cls("renpy.ui","_textbutton")
fn="game/screens.rpy"
class PyExpr(str):
    def __new__(cls,s,filename,line):
        obj=str.__new__(cls,s);obj.filename=filename;obj.linenumber=line;obj.py=3;return obj
    def __getnewargs__(self):return (str(self),self.filename,self.linenumber)
PyExpr.__module__="renpy.ast";setattr(mod("renpy.ast"),"PyExpr",PyExpr)
def display_node(line,name,style,target,args=(),keywords=(),children=()):
    return node(display,serial=line,location=(fn,line),keyword=list(keywords),children=list(children),
      displayable=target,scope=False,child_or_fixed=False,style=style,pass_context=False,imagemap=False,
      hotspot=False,replaces=False,default_keywords={},variable=None,unique=False,positional=list(args),name=name)
b=display_node(5,"textbutton","button",button,('"English"',),[("action",PyExpr('Language("english")',fn,5))])
row=display_node(4,"hbox","hbox",mb,children=[b])
s=node(screencls,serial=1,location=(fn,3),keyword=[],children=[row],name="preferences",
    modal="False",zorder="0",tag=None,variant="None",predict="None",sensitive="True",parameters=None,
    analysis=None,prepared=False,docstring=None,layer="'screens'",roll_forward="None")
a=node(astscreen,linenumber=3,col_offset=0,filename=fn,screen=s)
i=node(init,linenumber=3,col_offset=0,filename=fn,block=[a],priority=-500)
p=pickle.dumps(({"version":5003000},[i]),protocol=4)
blob=zlib.compress(p);raw=b"RENPY RPC2"+struct.pack("<III",1,34,len(blob))+bytes(12)+blob
(root/"original-screens.fixture").write_bytes(raw)
