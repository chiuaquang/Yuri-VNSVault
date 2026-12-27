// Simulate MV/MZ Window_Message at its end-of-text pause. Exact user report:
// dictionary contains translated lines but was populated after original page drew. Synthetic dialogue below.
const fs=require('fs'),vm=require('vm'),assert=require('assert');
const pairs=[
 ["“A Wanderer's Adventure”—for trying it,","“Cuộc phiêu lưu của lữ khách” – vì đã thử,"],
 ["thank you, traveler.","cảm ơn lữ khách."],
 ["First, choose your route.","Trước tiên, hãy chọn tuyến đường."],
 ["Please select your destination.","Vui lòng chọn điểm đến."],
 ["(You can change it later.)","(Bạn có thể đổi sau.)"]
];
for(const engine of ['RPG Maker MV','RPG Maker MZ']){
 let dictionary={},renders=0,providerCalls=0;
 const assist={options:{engine,liveTranslation:false},read:()=>dictionary,errors:[]};
 class Bitmap {initialize(){} drawText(t){return t;} measureTextWidth(t){return t.length;}}
 class Base {resetFontSettings(){} convertEscapeCharacters(t){return t;} drawText(t){return t;} drawTextEx(t){return t;}}
 class Message {constructor(){this.clear();}clear(){this._texts=[];this._choices=[];}add(t){this._texts.push(t);}setChoices(a){this._choices=a;}isBusy(){return this._texts.length>0;}isChoice(){return !!this._choices.length;}}
 const gm=new Message();
 class MsgWindow extends Base {
  constructor(){super();this.visible=true;this.pause=false;this._textState=null;}
  startMessage(){renders++;this.rendered=this.convertEscapeCharacters(gm._texts.join('\n'));this._textState={index:0};}
  endText(){this._textState=null;this.pause=true;}
  update(){}
 }
 const win=new MsgWindow();
 class Interpreter{
  constructor(lines){this._index=0;this._list=[{code:101,parameters:['',0,0,0,'']},...lines.map(t=>({code:401,parameters:[t]}))];}
  command101(){for(const cmd of this._list.slice(1))gm.add(cmd.parameters[0]);return true;}
 }
 const intervals=[];
 const ctx={TsumigeyaAssist:assist,Bitmap,DataManager:{onLoad(){}},Window_Base:Base,Game_Message:Message,Game_Interpreter:Interpreter,Window_Message:MsgWindow,$gameMessage:gm,SceneManager:{_scene:{_messageWindow:win}},setInterval:f=>{intervals.push(f);return intervals.length;},clearInterval:()=>{},setTimeout:()=>0,clearTimeout:()=>{},fetch:()=>{providerCalls++;throw Error('Saved translation must not request provider');},console};
 ctx.window=ctx;
 const context=vm.createContext(ctx);
 for(const file of ['translation.js','live.js'])vm.runInContext(fs.readFileSync('src/main/assets/tsumigeya-assist/'+file,'utf8'),context);
 for(const tick of intervals.slice())tick();
 const show=lines=>{gm.clear();new Interpreter(lines).command101();win.startMessage();win.endText();};
 const first=pairs.slice(0,2),second=pairs.slice(2);
 show(first.map(x=>x[0]));assert.equal(win.rendered,first.map(x=>x[0]).join('\n'));
 dictionary=Object.fromEntries(first);assist.replaceDictionary(dictionary);
 assert.equal(win.rendered,first.map(x=>x[1]).join('\n'),'late translation replaces current native dialogue');
 assert.equal(ctx.__YuriLive.status().saved,2);assert.equal(ctx.__YuriLive.status().applied,2);
 assert.equal(win.pause,false);assert.equal(renders,2,'redraw only once without advancing event');
 win.endText();win.update();assert.equal(renders,2);
 // Update arriving as a page is still typing should defer until it is paused.
 gm.clear();new Interpreter(second.map(x=>x[0])).command101();win.pause=false;win.startMessage();
 dictionary=Object.fromEntries(pairs);assist.replaceDictionary(dictionary);
 assert.equal(win.rendered,second.map(x=>x[0]).join('\n'));
 win.endText();win.update();
 assert.equal(win.rendered,second.map(x=>x[1]).join('\n'),'all three lines redrawn after end-of-text pause');
 show(second.map(x=>x[0]));assert.equal(win.rendered,second.map(x=>x[1]).join('\n'),'stored dialogue translates on next visit without waiting');
 // Do not restart current choice or replay effect codes.
 const code='Text with \\C[27] color';show([code]);let before=renders;
 assist.replaceDictionary({...dictionary,[code]:'Chữ có \\C[27] màu'});win.update();assert.equal(renders,before);
 const choice='Select a choice.';show([choice]);gm.setChoices(['Yes']);before=renders;
 assist.replaceDictionary({...dictionary,[choice]:'Chọn một lựa chọn.'});win.update();assert.equal(renders,before);
 assert.equal(providerCalls,0);assert.equal(assist.errors.length,0);
 console.log('PASS '+engine+' late five-line dictionary applies inside native box, no choice or control replay');
}
