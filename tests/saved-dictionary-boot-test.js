// Exercise actual Android loader, translation.js and live.js together, not
// a mocked translate() function. Synthetic game data with interrupted job size.
const fs=require('fs'),vm=require('vm'),assert=require('assert');
(async()=>{
for(const engine of ['RPG Maker MV','RPG Maker MZ']){
 const dictionary={};
 for(let i=0;i<16426;i++)dictionary['Visible dialogue number '+i]='Lời thoại số '+i;
 Object.assign(dictionary,{'Start game':'Bắt đầu','Known town':'Thị trấn','Hello \\C[27]':'Xin chào \\C[27]','Open the door':'Mở cửa'});
 let config={engine,sourceLanguage:'en',targetLanguage:'vi',translation:true,liveTranslation:false,displayMode:'translated',wordWrap:false};
 let state={enabled:true,auto:false,revision:'1',displayMode:'translated',sourceLanguage:'en',targetLanguage:'vi'};
 let intervals=new Map(),seq=0,requests=[],external=0,reads=0;
 class Bitmap {initialize(){} drawText(t){return t;} measureTextWidth(t){return t.length;}}
 class Base {resetFontSettings(){} convertEscapeCharacters(t){return t;} drawText(t){return t;} drawTextEx(t){return t;}}
 class Command extends Base {addCommand(name,symbol){this.command=[name,symbol];}}
 class Message {
  constructor(){this._texts=[];this._choices=[];}
  clear(){this._texts=[];this._choices=[];}
  add(t){this._texts.push(t);}
  setChoices(a){this._choices=a;}
  setSpeakerName(t){this.speaker=t;}
  isBusy(){return false;}
 }
 class Interpreter {
  constructor(list){this._index=0;this._list=list;}
  command101(){msg.add(this._list[1].parameters[0]);msg.add(this._list[2].parameters[0]);return true;}
  command102(){msg.setChoices(this._list[this._index].parameters[0]);return true;}
 }
 const msg=new Message(), dataMap={displayName:'Known town',events:[null,{pages:[{list:[
  {code:101,parameters:['',0,0,0,'']},
  {code:401,parameters:['Hello \\C[27]']},
  {code:401,parameters:['Visible dialogue number 16000']},
  {code:102,parameters:[['Open the door']]},
  {code:355,parameters:['Start game']}
 ]}]}]};
 function XHR(){this.open=(method,url)=>this.url=url;this.send=()=>{
  this.status=200;
  if(this.url.endsWith('config.json'))this.responseText=JSON.stringify(config);
  else if(this.url.endsWith('translations.json')){reads++;this.responseText=JSON.stringify(dictionary);}
  else this.responseText=fs.readFileSync('src/main/assets/tsumigeya-assist/'+this.url.split('/').pop(),'utf8');
 };}
 const ctx={XMLHttpRequest:XHR,DataManager:{onLoad(){}},Bitmap,Window_Base:Base,Window_Command:Command,Game_Message:Message,Game_Interpreter:Interpreter,$gameMessage:msg,
  document:{createElement:()=>({}),head:{appendChild:script=>vm.runInContext(script.textContent,context)},body:null},
  setInterval:(fn,ms)=>{intervals.set(++seq,{fn,ms});return seq;},clearInterval:i=>intervals.delete(i),setTimeout:()=>0,clearTimeout:()=>{},console,addEventListener:()=>{},
  fetch:async(url)=>{requests.push(url);if(url.endsWith('dictionary-state.json'))return {ok:true,json:async()=>state};if(url.endsWith('translations.json'))return {ok:true,json:async()=>dictionary};external++;throw Error('No translation provider may be called here');},
  __TSUMIGEYA_TOKEN__:'test'};
 const context=vm.createContext(ctx);ctx.window=ctx;
 vm.runInContext(fs.readFileSync('src/main/assets/tsumigeya-assist/android-loader.js','utf8'),context);
 vm.runInContext(fs.readFileSync('src/main/assets/tsumigeya-assist/live.js','utf8'),context);
 // Install the live interpreter hooks even while provider mode is OFF, as in normal boot.
 for(const item of Array.from(intervals.values()))if(item.ms===100)item.fn();
 const a=ctx.TsumigeyaAssist;
 assert.equal(a.translationReady,true);assert.equal(a.dictionaryCount(),16430);assert.deepEqual(a.errors,[]);
 assert.equal(reads,1,'large saved dictionary fetched only once at boot');
 // A live result must validate only its new row, not all 16k existing rows.
 // Count calls to the expensive regex path from the actual engine context.
 vm.runInContext("window.__validationCalls=0;(function(){var orig=String.prototype.match;String.prototype.match=function(){window.__validationCalls++;return orig.apply(this,arguments);};})();",context);
 for(let i=0;i<50;i++)a.mergeDictionary({['Live addition '+i]:'Bản dịch thêm '+i});
 assert.equal(a.dictionaryCount(),16480);
 assert.equal(a.knownText('Live addition 49'),'Bản dịch thêm 49');
 assert(ctx.__validationCalls<1000,'50 live merges must not revalidate 16k existing rows each time: '+ctx.__validationCalls);
 // Open/change display mode repeatedly without blocking XHR for the dictionary.
 for(let i=0;i<6;i++)a.enableTranslation(i%2?'translated':'original');
 assert.equal(reads,1,'mode changes never fetch another large dictionary synchronously');

 ctx.$dataMap=dataMap;ctx.DataManager.onLoad(dataMap);
 assert.equal(dataMap.displayName,'Thị trấn','map display name immediately restored');
 const list=dataMap.events[1].pages[0].list;
 const it=new Interpreter(list);assert.equal(it.command101(),true,'saved dialogue does not wait for provider');
 assert.deepEqual(msg._texts,['Xin chào \\C[27]','Lời thoại số 16000']);
 it._index=3;it.command102();assert.deepEqual(msg._choices,['Mở cửa']);
 const cmd=new Command();cmd.addCommand('Start game','newGame');assert.deepEqual(cmd.command,['Bắt đầu','newGame']);
 assert.equal(new Bitmap().drawText('Start game'),'Bắt đầu');
 assert.equal(list[4].parameters[0],'Start game','script code never rewritten');
 assert.equal(external,0,'saved boot must not retranslate');
 // On refresh, when a previously translated row was reviewed, reuse its original
 // source key, not the previously rendered translation. Original mode is honored.
 dictionary['Known town']='Thị trấn mới';dictionary['Hello \\C[27]']='Chào bạn \\C[27]';state={...state,revision:'2'};
 let poll=Array.from(intervals.values()).find(x=>x.ms===2500).fn;
 poll();await new Promise(r=>setImmediate(r));
 assert.equal(dataMap.displayName,'Thị trấn mới');
 msg.clear();it._index=0;it.command101();assert.equal(msg._texts[0],'Chào bạn \\C[27]');
 assert.equal(a.knownText('  Hello \\C[27]  '),'  Chào bạn \\C[27]  ');
 state={...state,enabled:false};poll();await new Promise(r=>setImmediate(r));msg.clear();it.command101();assert.equal(msg._texts[0],'Hello \\C[27]');
 state={...state,enabled:true};poll();await new Promise(r=>setImmediate(r));msg.clear();it.command101();assert.equal(msg._texts[0],'Chào bạn \\C[27]');
 assert.equal(external,0);
 console.log('PASS '+engine+' initial boot with 16,430 saved dictionary rows, explicit enabled and no active auto/live job; map/menu/dialogue/choice render and refresh without provider');
}
})().catch(e=>{console.error(e);process.exitCode=1;});
