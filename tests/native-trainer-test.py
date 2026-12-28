#!/usr/bin/env python3
"""Synthetic native trainer test, using the exact packaged engine hook."""
import importlib.util, json, pathlib, sys, types, time
class Trainer:
    current_epoch = 1
    enabled = True
    cmd = ""
    state = {}
    requested = True
    @classmethod
    def snapshotRequested(cls): return cls.requested
    @classmethod
    def epoch(cls): return cls.current_epoch
    @classmethod
    def isEnabled(cls): return cls.enabled
    @classmethod
    def takeCommand(cls):
        out = cls.cmd; cls.cmd = ""; return out
    @classmethod
    def publish(cls, payload): cls.state = json.loads(payload)
class Translation:
    @classmethod
    def translateText(cls,text): return text
    @classmethod
    def generation(cls): return 0
class Text:
    def set_text(self,text,*args,**kwargs): self.text=list(text)
class Hero:
    __module__="store"
    def __init__(self):
        self.hp=10; self._secret=999
class Potion:
    __module__="store"
    def __init__(self):
        self.name="Healing Potion"; self.count=2; self.price=30
class Player:
    __module__="store"
    def __init__(self):
        self.inventory=[Potion()]
        self.relations={"Alice":{"affection":3}}
        self.cycle=self
renpy=types.ModuleType("renpy")
renpy.store=types.SimpleNamespace(gold=1, courage=2.5, route="intro", questCompleted=False, cashLabelWidth=8, scriptGold=55,
                                  bag={"apple":2,1:7,"1":8}, ranks=[1,2],
                                  hero=Hero(), player=Player(), main_menu=False, _secret=999, persistent=5)
renpy.game=types.SimpleNamespace(context=lambda:types.SimpleNamespace(init_phase=False))
renpy.config=types.SimpleNamespace(periodic_callbacks=[],after_load_callbacks=[],start_callbacks=[])
redraw=[]
renpy.restart_interaction=lambda:redraw.append("restart")
renpy.retain_after_load=lambda:redraw.append("retain")
renpy.text=types.ModuleType("renpy.text")
text_mod=types.ModuleType("renpy.text.text");text_mod.Text=Text
renpy.text.text=text_mod
sys.modules["renpy"]=renpy;sys.modules["renpy.text"]=renpy.text;sys.modules["renpy.text.text"]=text_mod
jnius=types.ModuleType("jnius");jnius.autoclass=lambda name:Trainer if name.endswith("NativeTrainerBridge") else Translation
sys.modules["jnius"]=jnius
path=pathlib.Path(__file__).resolve().parents[1]/"renpy-plugin/runtime/yuri_native_translation.py"
spec=importlib.util.spec_from_file_location("hook",path);hook=importlib.util.module_from_spec(spec);spec.loader.exec_module(hook)
hook.init()
def tick():
    hook._trainer_last=0;hook._trainer_each_tick()
def rows():return {r["name"]:r for r in Trainer.state["variables"]}
def command(action,name=None,value=None,**kw):
    r=rows().get(name,{"key":""})
    args=dict(epoch=Trainer.current_epoch,session=Trainer.state["session"],id="test-"+str(time.time()),expires=int(time.time()*1000)+10000,
              action=action,key=r["key"],value=value)
    args.update(kw);Trainer.cmd=json.dumps(args);tick();return Trainer.state
tick()
assert "gold" in rows() and "hero.hp" in rows() and "bag[apple]" in rows() and "ranks[1]" not in rows()
assert len([r for r in Trainer.state["variables"] if r["name"]=="bag[1]"])==2
assert not any("secret" in name or name in ("persistent","main_menu","route","cashLabelWidth","scriptGold") or name.endswith(".price") or name.endswith(".name") for name in rows())
assert command("set", value=999, key=json.dumps([["store","scriptGold"]],separators=(",",":")))["error"] and renpy.store.scriptGold==55
assert hook._trainer_each_tick in renpy.config.periodic_callbacks and hook._trainer_reset in renpy.config.after_load_callbacks
print("PASS scalar and game object enumeration; no private or engine vars")
assert "player.inventory[0] (Healing Potion).count" in rows()
assert "player.relations[Alice][affection]" in rows()
assert not any("cycle" in name for name in rows())
assert not command("set","player.inventory[0] (Healing Potion).count",19)["error"]
assert renpy.store.player.inventory[0].count==19
assert not command("lock","player.relations[Alice][affection]",25)["error"]
renpy.store.player.relations["Alice"]["affection"]=1;tick()
assert renpy.store.player.relations["Alice"]["affection"]==25
command("unlock","player.relations[Alice][affection]")
print("PASS nested item and relationship fields, display hint, lock and cycle safety")
assert not command("set","gold",50)["error"] and renpy.store.gold==50
assert not command("set","bag[apple]",19)["error"] and renpy.store.bag["apple"]==19
assert command("set","ranks[1]",11)["error"] and renpy.store.ranks[1]==2
assert not command("set","hero.hp",100)["error"] and renpy.store.hero.hp==100
assert not command("set","courage",3)["error"] and renpy.store.courage==3.0
assert not command("set","questCompleted",True)["error"] and renpy.store.questCompleted is True
assert redraw
print("PASS typed in-game variable updates and redraw")
assert not command("lock","gold",999)["error"]
renpy.store.gold=1;tick();assert renpy.store.gold==999 and rows()["gold"]["locked"]
assert not command("unlock","gold")["error"]
renpy.store.gold=12;tick();assert renpy.store.gold==12 and not rows()["gold"]["locked"]
assert not command("lock","gold",77)["error"];assert not command("reset")["error"]
renpy.store.gold=10;tick();assert renpy.store.gold==10
print("PASS lock, restore while playing, unlock and reset")
assert command("set","gold","bad")["error"] and renpy.store.gold==10
assert command("set","gold",200,session="old")["error"] and renpy.store.gold==10
assert command("set","gold",200,expires=0)["error"] and renpy.store.gold==10
assert command("set","gold",200,key='["store","_secret"]')["error"] and renpy.store._secret==999
print("PASS rejects invalid types, expired sessions, and unlisted paths")
command("lock","gold",77);renpy.config.after_load_callbacks[0]();renpy.store.gold=14;tick();assert renpy.store.gold==14
renpy.store.main_menu=True;tick();assert not Trainer.state["ready"] and not Trainer.state["variables"]
renpy.store.main_menu=False;tick();command("lock","gold",77);Trainer.enabled=False;Trainer.current_epoch+=1
renpy.store.gold=14;tick();assert renpy.store.gold==14 and not hook._trainer_locks
print("PASS load, main menu and disabled trainer release locks")

# Closed panel should not traverse the game's potentially enormous store.
Trainer.enabled=True;Trainer.current_epoch+=1;Trainer.requested=False
calls=[]
saved_rows=hook._trainer_rows
def count_rows(*args,**kwargs):
    calls.append(True)
    return saved_rows(*args,**kwargs)
hook._trainer_rows=count_rows
tick();tick();assert not calls
Trainer.requested=True;tick();assert calls
command("lock","gold",111)
Trainer.requested=False;renpy.store.gold=3;tick()
assert renpy.store.gold==111
Trainer.requested=True;command("unlock","gold")
Trainer.requested=False;calls[:]=[];tick();assert not calls
print("PASS idle trainer does not traverse store; locked values still maintained")
