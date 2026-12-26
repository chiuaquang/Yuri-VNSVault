const fs=require('fs'),vm=require('vm'),assert=require('assert');
const source=fs.readFileSync('src/main/assets/tsumigeya-assist/translation.js','utf8');
let pending=new Map(), sequence=0;
const assist={read:()=>({'Hello world':'Xin chào thế giới','Start':'Bắt đầu'}),options:{displayMode:'translated'},errors:[]};
class Bitmap { initialize(){} drawText(t){return t;} measureTextWidth(t){return t.length;} }
class Base {resetFontSettings(){} convertEscapeCharacters(t){return t;} }
class Msg {add(t){this.text=t;} setChoices(t){this.choices=t;} }
const ctx={TsumigeyaAssist:assist,DataManager:{onLoad(){}},Bitmap,Window_Base:Base,Game_Message:Msg,document:undefined,
setInterval:f=>{pending.set(++sequence,f);return sequence;},clearInterval:i=>pending.delete(i),setTimeout:f=>0,clearTimeout:i=>{},console,addEventListener:()=>{}};
ctx.window=ctx;
vm.runInNewContext(source,ctx);
assert.equal(assist.translationReady,true);
assert.equal(assist.dictionaryCount(),2);
const m=new Msg();m.add('Hello world');assert.equal(m.text,'Xin chào thế giới');
m.setChoices(['Start']);assert.equal(m.choices[0],'Bắt đầu');
assist.replaceDictionary({'Another line':'Dòng khác'});
m.add('Another line');assert.equal(m.text,'Dòng khác');
assert.equal(assist.dictionaryCount(),1);
console.log('PASS RPG MV/MZ message and choice hooks use and refresh the active dictionary');
