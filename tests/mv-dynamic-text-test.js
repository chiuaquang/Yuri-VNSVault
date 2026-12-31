'use strict';
const fs=require('fs'),vm=require('vm'),assert=require('assert');
const code=fs.readFileSync('src/main/assets/tsumigeya-assist/live.js','utf8');
const dict=Object.create(null),calls=[],capture=[],raw={depth:0};let mode='translated',providerGate=null;
const has=(t)=>Object.prototype.hasOwnProperty.call(dict,t);
const assist={options:{liveTranslation:true},getDisplayMode:()=>mode,enableTranslation(){return true;},
 safeText:t=>typeof t==='string'&&/\p{L}/u.test(t)&&!/^\w+_\w+$/.test(t),
 safePair:(a,b)=>JSON.stringify(a.match(/<value\d+>|\n/g)||[])===JSON.stringify(b.match(/<value\d+>|\n/g)||[]),
 exactText:t=>has(t)?dict[t]:null,knownText:t=>has(t)?dict[t]:Object.values(dict).includes(t)?t:null,
 isTranslatedText:t=>Object.values(dict).includes(t),mergeDictionary:o=>Object.assign(dict,o),
 translate(t){capture.push(t);return has(t)?dict[t]:t;},isRawRender:()=>raw.depth>0,withRawRender(fn){raw.depth++;try{return fn();}finally{raw.depth--;}}};
const ctx={TsumigeyaAssist:assist,__TSUMIGEYA_TOKEN__:'fixture',setTimeout,clearTimeout,setInterval,clearInterval,console,
 fetch:async(url,opts)=>{assert.equal(url,'/__yuri_assist__/live');const ts=JSON.parse(opts.body).texts;calls.push(ts);if(providerGate)await providerGate;
 const out={};for(const t of ts)out[t]=({ 'Battle result text.':'Kết quả trận đấu.', '※Obtained <value1> EXP Shards':'※Nhận <value1> mảnh EXP', '<value1> EXP Points  distributed \nto everyone.':'Đã chia <value1> điểm EXP\ncho mọi người.', 'Lv.<value1>':'Cấp <value1>','Weak':'Yếu','弱':'Yếu','Pending scene label':'Nhãn cảnh chờ' })[t]||'Nhãn thử';return {ok:true,json:async()=>({enabled:true,translations:out})};}
};ctx.window=ctx;vm.createContext(ctx);vm.runInContext(`
function Game_Interpreter(){}; function Game_Message(){};function Window_Base(){};
Window_Base.prototype.drawText=function(t){return t;};
function Game_Screen(){};Game_Screen.prototype.getDTextPictureInfo=function(){return {value:this.value,originalValue:this.originalValue,windowFrame:!!this.frame};};
function Bitmap(){this.text='';this.disposed=false;};Bitmap.prototype.drawText=function(t){this.text+=t;};Bitmap.prototype.destroy=function(){this.disposed=true;};
function Sprite_Picture(){this.visible=true;this.parent={};};
Sprite_Picture.prototype.makeDynamicBitmap=function(){var old=this.dTextInfo;this._processText({drawText(){}});this.bitmap=new Bitmap();this.applyTextDecoration();this._processText(this.bitmap);};
Sprite_Picture.prototype._processText=function(bitmap){for(const ch of this.dTextInfo.value) this._processCharacter(ch,bitmap);};
Sprite_Picture.prototype._processCharacter=function(ch,bitmap){bitmap.drawText(ch);};Sprite_Picture.prototype._processNewLine=function(){};Sprite_Picture.prototype._processDrawIcon=function(){};Sprite_Picture.prototype.applyTextDecoration=function(){};
let activeInfo=null;
function NSprite(){this.visible=true;this.parent={};this.dTextInfo=null;};
NSprite.prototype.loadBitmap=function(){if(activeInfo)this.makeDynamicBitmap();};
NSprite.prototype.makeDynamicBitmap=function(){var helper={resetFontSettings(){}};helper.resetFontSettings(activeInfo);this._processText({drawText(){}});this.bitmap=new Bitmap();this.applyTextDecoration();this._processText(this.bitmap);};
NSprite.prototype._processText=function(bitmap){for(const ch of activeInfo.value)this._processCharacter(ch,bitmap);};
NSprite.prototype._processCharacter=Sprite_Picture.prototype._processCharacter;NSprite.prototype._processNewLine=function(){};NSprite.prototype._processDrawIcon=function(){};NSprite.prototype.applyTextDecoration=function(){};
var screen=new Game_Screen();
function createDynamic(value,custom,frame){screen.value=value;screen.originalValue=value;screen.frame=frame;var info=screen.getDTextPictureInfo();var sprite;
if(custom){activeInfo=info;sprite=new NSprite();sprite.loadBitmap();sprite.dTextInfo=info;activeInfo=null;}
else{sprite=new Sprite_Picture();sprite.dTextInfo=info;sprite.makeDynamicBitmap();}if(frame)sprite._frameWindow={cursor:'keep'};return sprite;}
`,ctx);vm.runInContext(code,ctx);
const create=(t,c,frame=false)=>{ctx.testText=t;return vm.runInContext('createDynamic(testText,'+c+','+frame+')',ctx);};const sleep=ms=>new Promise(r=>setTimeout(r,ms));
(async()=>{
 dict['Battle result text.']='Kết quả trận đấu.';
 let cached=create('Battle result text.\n',true);assert.equal(cached.bitmap.text,'Kết quả trận đấu.\n');assert.equal(cached.dTextInfo.value,'Battle result text.\n');assert.equal(cached.dTextInfo.originalValue,'Battle result text.\n');
 let frame=create('Battle result text.\n',false,true),frameObject=frame._frameWindow,frameOriginalBitmap=frame.bitmap;
 let result=create('※Obtained 0 EXP Shards\n',true),dist=create('32 EXP Points  distributed \nto everyone.\n',true),lv=create('\x1bC[4]Lv.20\n',false);
 let removed=create('Pending scene label\n',true);removed.parent=null;
 const originalBitmap=result.bitmap;
 assert.equal(result.bitmap.text,'※Obtained 0 EXP Shards\n');let bitmap=new ctx.Bitmap();bitmap.drawText('Weak');bitmap.drawText('W');
 let beforeGlyph=ctx.__YuriLive.status().pending;bitmap.drawText('弱');assert.equal(ctx.__YuriLive.status().pending,beforeGlyph);
 let cjk=create('\x1bC[4]弱\n',true),split=create('弱\x1bC[1]強\n',true);
 await sleep(250);const requested=calls.flat();assert(requested.includes('※Obtained <value1> EXP Shards'));assert(requested.includes('<value1> EXP Points  distributed \nto everyone.'));
 assert(requested.includes('Lv.<value1>'));assert(requested.includes('Weak'));assert(requested.includes('弱'));assert(!requested.includes('強'));assert(!requested.includes('W'));assert(!requested.some(x=>x.includes('\x1b')));assert(!requested.includes('Battle result text.'));
 assert.equal(result.bitmap.text,'※Nhận 0 mảnh EXP\n');assert.equal(dist.bitmap.text,'Đã chia 32 điểm EXP\ncho mọi người.\n');assert.equal(lv.bitmap.text,'\x1bC[4]Cấp 20\n');assert.equal(removed.bitmap.text,'Pending scene label\n');assert.equal(cjk.bitmap.text,'\x1bC[4]Yếu\n');assert.equal(split.bitmap.text,'弱\x1bC[1]強\n');
 assert.equal(result.dTextInfo.value,'※Obtained 0 EXP Shards\n');assert.equal(dist.dTextInfo.originalValue,'32 EXP Points  distributed \nto everyone.\n');
 assert(ctx.__YuriLive.status().applied>=3);const count=calls.flat().length;
 let reused=create('※Obtained 99 EXP Shards\n',true);assert.equal(reused.bitmap.text,'※Nhận 99 mảnh EXP\n');
 let blocked=create('Code_Identifier\n',true);assert.equal(blocked.bitmap.text,'Code_Identifier\n');let unsupported=create('Unknown\x1b? text\n',true);assert.equal(unsupported.bitmap.text,'Unknown\x1b? text\n');
 await sleep(180);assert.equal(calls.flat().length,count);
 const firstOwned=result.bitmap;mode='original';ctx.__YuriLive.dictionaryChanged();await sleep(0);assert.equal(result.bitmap.text,'※Obtained 0 EXP Shards\n');assert(firstOwned.disposed&&!originalBitmap.disposed);assert.equal(frame.bitmap.text,'Battle result text.\n');assert.equal(frame._frameWindow,frameObject);assert(!frameOriginalBitmap.disposed);const secondOwned=result.bitmap;
 mode='translated';ctx.__YuriLive.dictionaryChanged();await sleep(0);assert.equal(result.bitmap.text,'※Nhận 0 mảnh EXP\n');assert(secondOwned.disposed);assert.equal(frame.bitmap.text,'Kết quả trận đấu.\n');assert.equal(frame._frameWindow,frameObject);
 ctx.__YuriLive.setEnabled(false);console.log('PASS dynamic DText whole render, numeric reuse, saved cache immediately, async native bitmap refresh, escape/original data preservation, stale sprite untouched, full bitmap labels and no glyph requests');
})().catch(e=>{console.error(e);process.exitCode=1;});
