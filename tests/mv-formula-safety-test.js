"use strict";
const fs=require("fs"),vm=require("vm"),assert=require("node:assert/strict");
const source=fs.readFileSync("src/main/assets/tsumigeya-assist/translation.js","utf8");
const formula="100 + textSize * 10";
const poisoned={"100 + textSize * 10":"100 + Textsize * 10","A label":"Một nhãn","Hello world":"Xin chào thế giới"};
const assist={read:()=>poisoned,options:{displayMode:"translated",fontScale:1},errors:[]};
class Bitmap{constructor(){this.fontSize=24;}drawText(t){return t;}measureTextWidth(t){return t.length;}}
class Base{convertEscapeCharacters(t){return t;}drawTextEx(t){return this.convertEscapeCharacters(t);}textSizeEx(t){return this.convertEscapeCharacters(t);}}
class Message extends Base{constructor(){super();this.contents=new Bitmap();}contentsWidth(){return 500;}startMessage(){return this.convertEscapeCharacters(gm.allText());}}
class GameMessage{constructor(){this._texts=[];}add(t){this._texts.push(t);}allText(){return this._texts.join("\n");}setChoices(t){this.choices=t;}}
const gm=new GameMessage(),ctx={DataManager:{onLoad(){}},Bitmap,Window_Base:Base,Window_Message:Message,Game_Message:GameMessage,$gameMessage:gm,TsumigeyaAssist:assist,setInterval:()=>1,clearInterval:()=>{},setTimeout:()=>0,console};
ctx.window=ctx;vm.runInNewContext(source,ctx);
assert.equal(assist.translationReady,true);
for(const t of [formula,"base + rate * 2","(textSize + 1) * 10","speed - 1","value >= 5","foo.bar + 1","a ? b : c","Hello world\n100 + textSize * 10"]) assert.equal(assist.safeText(t),false,t);
for(const t of ["Well-being","Good morning!","What now?","I have 10 apples + 2 oranges.","Hello world"]) assert.equal(assist.safeText(t),true,t);
assert.equal(assist.safePair(formula,poisoned[formula]),false);
assert.equal(assist.safePair("Normal label",formula),false);
const base=new Base(),msg=new Message();
// Reproduce the real MessageSkip parameter conversion/evaluation boundary
// with a synthetic scope; even a poisoned saved dictionary cannot change it.
function autoWait(window,parameter){const textSize=14;return eval(window.convertEscapeCharacters(parameter));}
assert.equal(autoWait(base,formula),240);
assert.equal(autoWait(msg,formula),240);
assert.equal(base.convertEscapeCharacters("A label"),"A label","general utility must not translate arbitrary inputs");
assert.equal(base.drawTextEx("A label"),"Một nhãn","native display still applies cached translation");
assert.equal(base.textSizeEx("A label"),"Một nhãn","display measurement still matches translated text");
gm.add("Hello world");
assert.equal(msg.startMessage(),"Xin chào thế giới","message still translated immediately");
assist.mergeDictionary({[formula]:"100 + Textsize * 10"});
assert.equal(autoWait(base,formula),240,"live response cannot poison expression");
assist.replaceDictionary({[formula]:"100 + Textsize * 10","A label":"Một nhãn"});
assert.equal(autoWait(msg,formula),240,"old snapshot cannot reinsert expression");
console.log("PASS MessageSkip arithmetic with poisoned cache; generic converter raw, native display translated, live and snapshot blocked.");
