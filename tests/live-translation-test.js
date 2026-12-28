const fs=require('fs'),vm=require('vm'),assert=require('assert');
const translations={};
const assist={options:{liveTranslation:false},exactText(t){return Object.prototype.hasOwnProperty.call(translations,t)?translations[t]:null;},knownText(t){
  if(Object.prototype.hasOwnProperty.call(translations,t))return translations[t];
  return Object.values(translations).includes(t)?t:null;
},mergeDictionary(next){Object.assign(translations,next);},enableTranslation(){return true;}};
class GameMessage {constructor(){this._texts=[];this._choices=[];}isBusy(){return false;}add(t){this._texts.push(t);}setSpeakerName(t){this.name=t;}}
const gm=new GameMessage();
class Interpreter {constructor(){this._index=0;this._list=[{code:101,parameters:['',0,0,0,'']},{code:401,parameters:['Open the red door.']},{code:102,parameters:[['Yes','No']]}];}command101(){for(let i=1;this._list[i]&&this._list[i].code===401;i++)gm.add(this._list[i].parameters[0]);return true;}command102(){return true;}command105(){return true;}}
class Base {drawText(t){return t;}drawTextEx(t){return t;}}
class MsgWindow extends Base {startMessage(){return gm._texts[0];}}
let requests=0,busyResponses=0,confirmPressed=false,lastRequest=[];const ctx={TsumigeyaAssist:assist,Game_Interpreter:Interpreter,Game_Message:GameMessage,Window_Base:Base,Window_Message:MsgWindow,$gameMessage:gm,__TSUMIGEYA_TOKEN__:'test',
Input:{isTriggered:key=>key==='ok'&&confirmPressed},fetch:async(url,options)=>{requests++;assert.equal(url,'/__yuri_assist__/live');assert.equal(options.headers['X-Tsumigeya-Token'],'test');const body=JSON.parse(options.body);lastRequest=body.texts;if(busyResponses-->0)return {ok:true,json:async()=>({translations:{},enabled:true,busy:true,error:''})};const mapped={};for(const t of body.texts)mapped[t]={'Open the red door.':'Mở cánh cửa đỏ.','Yes':'Có','No':'Không'}[t]||'Bản dịch thử';
return {ok:true,json:async()=>({translations:mapped,enabled:true,error:''})};},setTimeout,clearTimeout,setInterval,clearInterval,Map,Set,Promise,Date,console};ctx.window=ctx;
(async()=>{vm.runInNewContext(fs.readFileSync('src/main/assets/tsumigeya-assist/live.js','utf8'),ctx);
 const gi=new Interpreter();
 assert.equal(gi.command101(),true);assert.equal(requests,0);gm._texts=[];
 ctx.__YuriLive.setEnabled(true);
 assert.equal(gi.command101(),false,'interpreter yields before untranslated dialogue');
 await new Promise(r=>setTimeout(r,180));
 assert.equal(gi.command101(),true,'interpreter resumes after translation');
 assert.equal(gm._texts[0],'Mở cánh cửa đỏ.');
 assert.equal(new Base().drawText('Yes'),'Có');
 assert.equal(requests,1,'same dialogue and choice use one request');
 ctx.__YuriLive.setEnabled(false);gm._texts=[];assert.equal(gi.command101(),true);assert.equal(gm._texts[0],'Mở cánh cửa đỏ.','saved dictionary remains active after stopping live provider');
 // A map may already have localized event parameters; exact original metadata must survive and be used as dictionary key.
 gi._list[1]._yuriOriginalText='Open the red door.';gi._list[1].parameters[0]='Bản dịch cũ';
 gm._texts=[];assert.equal(gi.command101(),true);
 const recent=ctx.__YuriLive.editingEntries();assert(recent.some(e=>e.source==='Open the red door.'),'editor sees exact original, not localized parameter');
 assert(!recent.some(e=>e.source==='Bản dịch cũ'),'localized text is not substituted for original key');
 gm.isBusy=()=>true;assert.equal(ctx.__YuriLive.applyManual('Open the red door.','Mở cửa đã sửa.'),true);
 assert.equal(gm._texts[0],'Mở cửa đã sửa.','current message updates after manual edit');
 gm.isBusy=()=>false;gm._texts=[];gi.command101();
 assert.equal(gm._texts[0],'Mở cửa đã sửa.','future appearances use manual review even with live service disabled');
 assert.equal(translations['Open the red door.'],'Mở cửa đã sửa.','manual edit merged into active dictionary');
 const saved=new Interpreter();saved._list=[{code:101,parameters:['',0,0,0,'']},{code:401,parameters:['Stored paragraph one']},{code:401,parameters:['Stored paragraph two']}];
 translations['Stored paragraph one\nStored paragraph two']='Đoạn một\nĐoạn hai';
 gm._texts=[];ctx.__YuriLive.setEnabled(true);
 assert.equal(saved.command101(),true,'whole saved paragraph skips provider wait');
 assert.deepEqual(gm._texts,['Đoạn một','Đoạn hai']);
 await new Promise(r=>setTimeout(r,180));assert.equal(requests,1,'already saved paragraph never sent to provider again');
 const next=new Interpreter();next._list=[{code:101,parameters:['',0,0,0,'']},{code:401,parameters:['First, choose your route.']},{code:401,parameters:['Please select your destination.']},{code:401,parameters:['(You can change it later.)']}];
 gm._texts=[];busyResponses=2;
 assert.equal(next.command101(),false,'new multi-line dialogue waits');
 await new Promise(r=>setTimeout(r,500));confirmPressed=true;
 assert.equal(next.command101(),false,'normal confirm cannot skip pending translation');
 confirmPressed=false;
 await new Promise(r=>setTimeout(r,450));
 assert.equal(next.command101(),true,'temporary busy result retries without 30-second cooldown');
 assert.equal(gm._texts[0],'Bản dịch thử','translated text replaces English after retry');
 assert.equal(gm._texts[1],'Bản dịch thử','second line translated');
 assert.equal(gm._texts[2],'Bản dịch thử','third line translated');
 assert.equal(requests,4,'two busy responses and one successful retry');
 for(let n=0;n<48;n++)ctx.__YuriLive.enqueue('Background menu label '+n,false);
 const foreground=new Interpreter();foreground._list=[{code:101,parameters:['',0,0,0,'']},{code:401,parameters:['A new foreground message.']}];
 gm._texts=[];assert.equal(foreground.command101(),false);
 await new Promise(r=>setTimeout(r,150));
 assert.deepEqual(lastRequest,['A new foreground message.'],'foreground dialogue bypasses full background queue');
 assert.equal(foreground.command101(),true);
 assert.equal(gm._texts[0],'Bản dịch thử');
 // A saved first line never waits for a brand-new next line or choice.
 translations["Already translated dialogue."]="Thoại đã dịch.";
 const partial=new Interpreter();partial._list=[{code:101,parameters:['',0,0,0,'']},{code:401,parameters:['Already translated dialogue.']},{code:401,parameters:['Another new next line.']}];
 gm._texts=[];assert.equal(partial.command101(),true,'partial page must not wait on provider');
 assert.deepEqual(gm._texts,['Thoại đã dịch.','Another new next line.']);
 ctx.__YuriLive.setEnabled(false);
 console.log('PASS live MV/MZ interpreter waits, batches dialogue/choices, displays result, caches, and stops');
})().catch(e=>{console.error(e);process.exitCode=1;});
