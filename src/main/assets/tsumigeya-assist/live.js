/*
 * Yuri VNSVault live MV/MZ translation.
 * Interpreter wait/render-refresh approach adapted from TrRPG 2.2.0 (MIT,
 * copyright 2026 Dex Bill, github.com/chiuaquang/TrRPG).
 * All provider calls go through the token-protected Android local bridge.
 */
(function(){
'use strict';
function boot(){
if(window.__YuriLive)return;
var assist=window.TsumigeyaAssist, enabled=false, generation=0, running=false, timer=0;
var queue=new Map(),cooldown=new Map(),windows=new Set(),localCache=new Map(),localTargets=new Set(),waitLimit=8000,overlay=null;
var recent=new Map(),manual=new Map(),executing=null,activeTexts=[],activeChoices=[],activeSpeaker="",refreshPending=false;
var dynamicSprites=new Map(),pendingDText=null,dynamicRefresh=false,pictureRenderer=null,customRenderer=null;
function hud(text,keep){
 if(typeof document==='undefined'||!document.body)return;
 if(!overlay){overlay=document.createElement('div');overlay.id='yuri-live-status';overlay.style.cssText='position:fixed;z-index:2147483000;top:6px;left:50%;transform:translateX(-50%);max-width:92vw;color:white;background:rgba(45,30,50,.90);border:1px solid #db5985;border-radius:9px;padding:6px 10px;font:14px sans-serif;white-space:pre-wrap;text-align:center;pointer-events:none;display:none';document.body.appendChild(overlay);}
 overlay.textContent=text;overlay.style.display=text?'block':'none';clearTimeout(overlay._timer);
 if(text&&!keep)overlay._timer=setTimeout(function(){overlay.style.display='none';},3200);
}
function useful(t){
 if(assist&&assist.safeText)return assist.safeText(t);
 return typeof t==='string'&&t.length<=4096&&/\p{L}/u.test(t.replace(/\\[A-Za-z]+(?:\[[^\]]*\])?|\{[^}]+\}|\[[^\]]+\]|【[A-Z]{1,8}\d{1,8}[A-Z]*】|\b(?:[A-Za-z]{1,8}\d{1,8}[A-Za-z]{0,5}|B?\d{1,4}F)\b/g,''))&&!/^\s*(?:\/\/|#|@)/.test(t)&&!/^\S*[_$]\S*$/.test(t)&&!(/\.(?:png|jpg|ogg|wav|json|js|rvdata2?)$/i.test(t));
}
function known(t){if(typeof t!=='string')return null;if(manual.has(t))return manual.get(t);if(localCache.has(t))return localCache.get(t);if(localTargets.has(t))return t;return assist&&assist.knownText?assist.knownText(t):null;}
function displayKnown(t){if(typeof t!=='string')return null;if(localTargets.has(t)||(assist&&assist.isTranslatedText&&assist.isTranslatedText(t)))return t;return known(t);}
// Plugins such as MV's message-core may add <WordWrap> or control codes
// between the interpreter and Game_Message.add. Keep the decoration while
// looking up the original line; never feed the injected tag to the provider.
function preserveDecoration(incoming,source,translated){
 if(typeof incoming==='string'&&typeof source==='string'&&source&&incoming!==source){
  var pos=incoming.indexOf(source);
  if(pos>=0&&incoming.indexOf(source,pos+source.length)<0)return incoming.slice(0,pos)+translated+incoming.slice(pos+source.length);
 }
 return translated;
}
function renderResolved(self,orig,args){return assist&&assist.withRawRender?assist.withRawRender(function(){return orig.apply(self,args);}):orig.apply(self,args);}
function remember(t,value){
 if(typeof t!=='string'||!useful(t))return;
 recent.delete(t);recent.set(t,typeof value==='string'?value:'');
 while(recent.size>40)recent.delete(recent.keys().next().value);
}
function exact(t){if(manual.has(t))return manual.get(t);if(localCache.has(t))return localCache.get(t);return assist&&assist.exactText?assist.exactText(t):null;}
function editable(){return Array.from(recent.entries()).reverse().map(function(e){return {source:e[0],translation:exact(e[0])===null?e[1]:exact(e[0])};});}
function gameMode(){return assist&&assist.getDisplayMode?assist.getDisplayMode():'translated';}
function originalText(c){return typeof c._yuriOriginalText==='string'?c._yuriOriginalText:c.parameters[0];}
function originalChoices(c){return Array.isArray(c._yuriOriginalChoices)?c._yuriOriginalChoices:(c.parameters[0]||[]);}
function sourceSpeaker(c){return typeof c._yuriOriginalSpeaker==='string'?c._yuriOriginalSpeaker:c.parameters[4];}
function applyManual(source,translated){
 if(!useful(source)||typeof translated!=='string'||(assist&&assist.safePair&&!assist.safePair(source,translated)))return false;
 manual.set(source,translated);localCache.set(source,translated);localTargets.add(translated);
 assist=window.TsumigeyaAssist||assist;
 if(assist&&assist.enableTranslation)assist.enableTranslation('translated');
 if(assist&&assist.mergeDictionary){var next=Object.create(null);next[source]=translated;assist.mergeDictionary(next);}
 remember(source,translated);
 try{
  var gm=window.$gameMessage,scene=window.SceneManager&&SceneManager._scene,changed=false,choiceChanged=false;
  if(gm&&gm.isBusy()){
   activeTexts.forEach(function(t,i){if(t===source&&gm._texts&&i<gm._texts.length){gm._texts[i]=preserveDecoration(gm._texts[i],source,translated);changed=true;}});
   activeChoices.forEach(function(t,i){if(t===source&&gm._choices&&i<gm._choices.length){gm._choices[i]=translated;choiceChanged=true;}});
   if(activeSpeaker===source&&"_speakerName" in gm)gm._speakerName=translated;
   var msg=scene&&scene._messageWindow;
   // Restart only the currently displayed non-choice message; never advance the interpreter.
   if(changed&&msg&&(msg._textState||msg.pause)&&!(gm.isChoice&&gm.isChoice())&&msg.startMessage)msg.startMessage();
   var choice=scene&&(scene._choiceListWindow||(msg&&msg._choiceWindow));
   if(choiceChanged&&choice&&choice.visible&&choice.refresh){var index=choice.index?choice.index():-1;choice.refresh();if(index>=0&&choice.select)choice.select(index);}
  }
 }catch(_){}
 return true;
}
function schedule(delay){
 if(!enabled||running||timer||!queue.size)return;
 timer=setTimeout(function(){timer=0;pump();},delay||90);
}
function enqueue(t,urgent){
 if(!enabled||!useful(t)||known(t)!==null)return Promise.resolve(known(t)||t);
 if(cooldown.has(t)&&Date.now()-cooldown.get(t)<30000)return Promise.resolve(t);
 if(queue.has(t)){var old=queue.get(t);if(urgent)old.urgent=true;return old.promise;}
 if(queue.size>=48){
  if(!urgent)return Promise.resolve(t);
  // Never let an offscreen/background window starve the visible dialogue.
  var victim=Array.from(queue.values()).find(function(x){return !x.urgent&&!x.inflight;});
  if(!victim)return Promise.resolve(t);
  victim.resolve(victim.text);queue.delete(victim.text);
 }
 var resolve,promise=new Promise(function(r){resolve=r;});
 queue.set(t,{text:t,urgent:urgent,promise:promise,resolve:resolve,inflight:false,created:Date.now()});schedule();return promise;
}
function refreshWindows(){
 var copy=Array.from(windows);windows.clear();
 copy.forEach(function(w){try{if(w&&w.visible&&w.refresh&&!isMessage(w))w.refresh();}catch(_){}});
}
// Only redraw an already completed plain dialogue page. Do not replay embedded
// escape commands, wait/voice effects, active choices or script instructions.
function refreshCurrent(msg){
 if(!refreshPending||gameMode()!=='translated')return;
 var gm=window.$gameMessage;
 if(!gm||!gm.isBusy()||!msg||!msg.visible||!msg.pause||msg._textState||!msg.startMessage)return;
 if((gm.isChoice&&gm.isChoice())||(gm.isNumberInput&&gm.isNumberInput())||(gm.isItemChoice&&gm.isItemChoice()))return;
 var current=gm._texts;
 if(!Array.isArray(current)||!current.length)return;
 var originals=activeTexts.length===current.length?activeTexts:current;
 if(originals.some(function(t){return typeof t!=='string'||/[\\\x1b]/.test(t);})||current.some(function(t){return typeof t!=='string'||/[\\\x1b]/.test(t);}))return;
 var block=exact(originals.join('\n')), blockLines=typeof block==='string'?block.split('\n'):[];
 var changed=false, next=current.map(function(text,i){
   var value=exact(originals[i]);if(value===null&&blockLines.length===originals.length)value=blockLines[i];
   if(typeof value==='string'&&!/[\\\x1b]/.test(value)&&text===originals[i]&&value!==text){changed=true;return value;}
   return text;
 });
 refreshPending=false;
 if(!changed)return;
 gm._texts=next;
 // startMessage renders the same page, not an interpreter command. Reset
 // end-of-text pause and draw the now translated text at fast text speed.
 msg.pause=false;msg.startMessage();msg._showFast=true;
}
function dictionaryChanged(){
 refreshPending=true;scheduleDynamicRefresh();
 try{var scene=window.SceneManager&&SceneManager._scene;refreshCurrent(scene&&scene._messageWindow);}catch(_){}
}
function isMessage(w){return (window.Window_Message&&w instanceof Window_Message)||(window.Window_ChoiceList&&w instanceof Window_ChoiceList)||(window.Window_ScrollText&&w instanceof Window_ScrollText);}
function pump(){
 if(!enabled||running)return;
 // A workshop revision may have filled queued lines while the bridge was busy.
 queue.forEach(function(q,t){var value=known(t);if(!q.inflight&&value!==null){q.resolve(value);queue.delete(t);}});
 var items=Array.from(queue.values()).filter(function(x){return !x.inflight;});if(items.some(function(x){return x.urgent;}))items=items.filter(function(x){return x.urgent;});items=items.slice(0,8);
 if(!items.length)return;
 running=true;var ticket=generation,retryDelay=0;items.forEach(function(x){x.inflight=true;});
 fetch('/__yuri_assist__/live',{method:'POST',headers:{'Content-Type':'application/json','X-Tsumigeya-Token':window.__TSUMIGEYA_TOKEN__},body:JSON.stringify({texts:items.map(function(x){return x.text;})})}).then(function(r){
  if(!r.ok)throw new Error('HTTP '+r.status);return r.json();
 }).then(function(data){
  if(ticket!==generation)return;var found=data.translations||{};
  Object.keys(found).forEach(function(key){if(typeof found[key]==="string"){if(manual.has(key))found[key]=manual.get(key);localCache.set(key,found[key]);localTargets.add(found[key]);}});if(assist&&assist.mergeDictionary)assist.mergeDictionary(found);
  items.forEach(function(item){
   var result=known(item.text);
   if(result!==null){item.resolve(result);queue.delete(item.text);return;}
   // Android's live bridge returns busy when the workshop owns a text
   // reservation or another provider call is still running. Busy is not a
   // missing translation or a failed model: retry without poisoning cooldown.
   if(data.busy&&data.enabled!==false&&Date.now()-item.created<30000){
    item.inflight=false;retryDelay=350;return;
   }
   cooldown.set(item.text,Date.now());item.resolve(item.text);queue.delete(item.text);
  });
  if(data.enabled===false){enabled=false;queue.forEach(function(q){q.resolve(q.text);});queue.clear();hud(data.error||'Dịch trực tiếp đã dừng',false);}
  else if(data.error)hud(data.error,false);
  else hud('',false);
  // A provider may return after the interpreter's bounded wait. Redraw the
  // still-open native message rather than putting a translation in an overlay.
  dictionaryChanged();
  refreshWindows();
 }).catch(function(e){if(ticket===generation){items.forEach(function(item){cooldown.set(item.text,Date.now());queue.delete(item.text);item.resolve(item.text);});hud('Lỗi dịch trực tiếp: '+e.message,false);}}).finally(function(){if(ticket===generation){running=false;schedule(retryDelay);}});
}
function skip(){try{return (window.Input&&(Input.isTriggered('cancel')));}catch(_){return false;}}
function wait(it,texts){
 if(!enabled||gameMode()==='original')return false;
 var st=it._yuriLiveWait;
 if(st&&st.index===it._index&&st.list===it._list){
   if(st.done||texts.some(function(t){return typeof t==='string'&&t.trim()&&known(t)!==null;})||Date.now()-st.at>=waitLimit||(Date.now()-st.at>400&&skip())){it._yuriLiveWait=null;if(!st.done)hud('',false);return false;}return true;
 }
 var missing=texts.filter(function(t){return useful(t)&&known(t)===null&&(!cooldown.has(t)||Date.now()-cooldown.get(t)>=30000);});
 if(!missing.length)return false;
 // Already translated rows must not wait for an unrelated missing label.
 // Queue only misses. Existing words appear on the very first render.
 if(texts.some(function(t){return typeof t==='string'&&t.trim()&&known(t)!==null;})){
   Array.from(new Set(missing)).slice(0,12).forEach(function(t){enqueue(t,true);});return false;
 }
 st={index:it._index,list:it._list,at:Date.now(),done:false};it._yuriLiveWait=st;
 hud('Đang dịch trực tiếp… (B để bỏ qua)',true);
 Promise.all(Array.from(new Set(missing)).slice(0,12).map(function(t){return enqueue(t,true);})).then(function(){st.done=true;hud('',false);});
 return true;
}
function wrap(proto,name,handler){if(!proto||typeof proto[name]!=='function'||proto[name]._yuriLive)return;var original=proto[name];var fn=function(){return handler.call(this,original,arguments);};fn._yuriLive=true;proto[name]=fn;}
function collect(it,kind){
 var list=it._list||[],idx=it._index,first=list[idx]||{},p=first.parameters||[],out=[],j=idx+1;
 if(kind===102)return originalChoices(first);
 if(kind===101&&typeof sourceSpeaker(first)==='string')out.push(sourceSpeaker(first));
 var code=kind===105?405:401, lines=[];
 while(list[j]&&list[j].code===code){if(list[j].parameters)lines.push(originalText(list[j]));j++;}
 var cachedBlock=exact(lines.join('\n'));
 // A saved multi-line block can already render these lines. Only query
 // the provider for genuinely missing dialogue, speaker or choices.
 if(typeof cachedBlock!=='string'||cachedBlock.split('\n').length!==lines.length)out=out.concat(lines);else if(lines.length)out.push(lines.join('\n'));
 if(kind===101&&list[j]&&list[j].code===102)out=out.concat(originalChoices(list[j]));
 return out;
}
// DataManager may have localized command parameters before live.js runs.
// Use exact original metadata, temporarily restoring the raw source for the existing message hooks.
// Imported block translations remain a fallback when no exact per-line translation exists.
function executeOriginal(it,kind,fn,args){
 var list=it._list||[],idx=it._index,first=list[idx],changes=[],previous=executing;
 if(!first||!first.parameters)return fn.apply(it,args);
 var ctx={texts:[],covered:[],pos:0,choices:null,speaker:""};
 function set(p,i,value){changes.push([p,i,p[i]]);p[i]=value;}
 function choices(command){if(!command||!command.parameters)return;ctx.choices=originalChoices(command).slice();set(command.parameters,0,ctx.choices.slice());}
 if(kind===102)choices(first);
 else{
  if(kind===101&&typeof sourceSpeaker(first)==='string'){ctx.speaker=sourceSpeaker(first);if(ctx.speaker)set(first.parameters,4,ctx.speaker);}
  var j=idx+1,code=kind===105?405:401,commands=[];
  while(list[j]&&list[j].code===code&&list[j].parameters){commands.push(list[j]);ctx.texts.push(originalText(list[j++]));}
  var block=ctx.texts.join('\n'),blockValue=gameMode()!=='original'&&exact(block),blockLines=typeof blockValue==='string'?blockValue.split('\n'):[];
  commands.forEach(function(c,i){var source=ctx.texts[i],covered=exact(source)===null&&blockLines.length===ctx.texts.length,fallback=covered?blockLines[i]:source;ctx.covered[i]=covered;set(c.parameters,0,fallback);});
  if(kind===101&&list[j]&&list[j].code===102)choices(list[j]);
 }
 executing=ctx;
 try{return fn.apply(it,args);}finally{executing=previous;changes.reverse().forEach(function(x){x[0][x[1]]=x[2];});}
}
function substitute(){
 if(gameMode()!=='translated'||!window.$gameMessage)return;
 try{var tx=$gameMessage._texts||[];for(var i=0;i<tx.length;i++){var tr=displayKnown(tx[i]);if(tr!==null)tx[i]=tr;}var ch=$gameMessage._choices||[];for(var j=0;j<ch.length;j++){var c=displayKnown(ch[j]);if(c!==null)ch[j]=c;}}catch(_){}
}
// DTextPicture-like plugins measure/draw individual glyphs from a prebuilt
// visual string. Translate that full logical text before the two rendering
// passes, not setDTextPicture/plugin commands (which also feed game/save state).
function glyph(t){return /^\P{M}\p{M}*$/u.test(t);}
function sameNumbers(a,b){return JSON.stringify(a.match(/\d+(?:[.,]\d+)*/g)||[])===JSON.stringify(b.match(/\d+(?:[.,]\d+)*/g)||[]);}
function dynamicSpan(span,request,units,allowSingle){
 var match=/^([ \t\r\n]*)([\s\S]*?)([ \t\r\n]*)$/.exec(span),core=match&&match[2];
 if(!core||glyph(core)&&!allowSingle||!useful(core))return span;
 var direct=displayKnown(core),key=core,numbers=[],result=null;
 // Reuse already translated individual lines when the whole block is not
 // saved; preserve original separators and request only missing lines.
 if(direct===null&&/[\r\n]/.test(core)){
  var rows=core.split(/(\r\n|\r|\n)/);
  if(rows.some(function(row,i){return i%2===0&&displayKnown(row.trim())!==null&&row.trim();}))
   return match[1]+rows.map(function(row,i){return i%2===0?dynamicSpan(row,request,units,false):row;}).join('')+match[3];
 }
 if(direct!==null&&typeof direct==='string'&&sameNumbers(core,direct)&&(!assist||!assist.safePair||assist.safePair(core,direct)))result=direct;
 if(result===null&&!/%\d+|<value\d*>/i.test(core)){
  // Stable tokens prevent changing counters from flooding the provider and
  // preserve exact displayed values even when a translated word moves.
  key=core.replace(/(^|[^\p{L}\p{N}_])(\d+(?:[.,]\d+)*)(?=$|[^\p{L}\p{N}_])/gu,function(_,prefix,num){numbers.push(num);return prefix+'<value'+numbers.length+'>';});
  if(numbers.length>16){numbers=[];key=core;}
  if(numbers.length){
   var template=displayKnown(key);
   if(typeof template==='string'&&(!assist||!assist.safePair||assist.safePair(key,template))&&
    JSON.stringify(template.match(/<value\d+>/g)||[])===JSON.stringify(key.match(/<value\d+>/g)||[])){
    var restored=template.replace(/<value(\d+)>/g,function(_,n){return numbers[Number(n)-1];});
    if(sameNumbers(core,restored))result=restored;
   }
  }
 }
 if(units)units.push({source:key,known:result!==null,applied:result!==null&&result!==core});
 if(result===null&&request){
  if(assist&&assist.translate)assist.translate(key,false,true); // collect workshop misses too
  if(enabled&&useful(key)&&known(key)===null)enqueue(key,false);
 }
 if(request)remember(key,result===null?exact(key):(numbers.length?exact(key):result));
 return result===null?span:match[1]+result+match[3];
}
function resolveDynamic(value,request,units){
 if(typeof value!=='string'||value.length>4096||gameMode()==='original')return value;
 // Converted MV escape sequences contain control characters, not literal
 // backslashes. Keep these bytes outside both the dictionary/provider and the
 // translated spans; preserve exact original newline/space boundaries.
 var control=/\x1b(?:[A-Za-z]+(?:\[[^\]\r\n]*\]|<[^<>\r\n]*>)?|[{}.!|><^$\\])/g,parts=[],cursor=0,m;
 // Unknown control sequences are never submitted or replaced. Check before
 // queueing any segment, including C0 bytes except ordinary whitespace.
 var visible=value.replace(control,'');
 if(/[\x00-\x08\x0b\x0c\x0e-\x1f]/.test(visible))return value;
 // Only an explicitly complete DText CJK label, such as a single status
 // ideograph, is a translation unit. Raw Bitmap glyphs and color-split
 // one-glyph fragments stay untouched. The selected pair still controls
 // dictionary/provider source language eligibility.
 var whole=visible.trim(),allowSingle=glyph(whole)&&/[\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Hangul}]/u.test(whole);
 while((m=control.exec(value))!==null){
  if(m.index>cursor)parts.push(dynamicSpan(value.slice(cursor,m.index),request,units,allowSingle));
  parts.push(m[0]);cursor=m.index+m[0].length;
 }
 if(cursor<value.length)parts.push(dynamicSpan(value.slice(cursor),request,units,allowSingle));
 return parts.join('');
}
function dTextInfo(info){return info&&typeof info.value==='string'&&typeof info.originalValue==='string'&&info.value.length<=4096;}
function rawDynamic(fn){return assist&&assist.withRawRender?assist.withRawRender(fn):fn();}
function methodSource(fn){return typeof fn==='function'?Function.prototype.toString.call(fn):'';}
function pictureContract(proto){
 if(!proto)return false;
 var make=methodSource(proto.makeDynamicBitmap),process=methodSource(proto._processText);
 return /this\.dTextInfo\b/.test(make)&&/this\._processText\s*\(/.test(make)&&/new\s+Bitmap\s*\(/.test(make)&&
        /this\.dTextInfo\.value\b/.test(process)&&typeof proto._processCharacter==='function'&&typeof proto._processNewLine==='function';
}
function customContract(proto){
 if(!proto)return false;
 var make=methodSource(proto.makeDynamicBitmap),process=methodSource(proto._processText),load=methodSource(proto.loadBitmap);
 // Modified DTextPicture sprite constructors may store the current info in a
 // lexical variable instead of this.dTextInfo. Match the renderer contract,
 // not the game or plugin filename. The reference is returned by the getter.
 var m=/resetFontSettings\(\s*([A-Za-z_$][\w$]*)\s*\)/.exec(make);
 return m&&/this\._processText\s*\(/.test(make)&&/new\s+Bitmap\s*\(/.test(make)&&
  new RegExp('\\b'+m[1].replace(/\$/g,'\\$')+'\\.value\\b').test(process)&&load.indexOf(m[1])>=0&&
  typeof proto._processCharacter==='function'&&typeof proto._processNewLine==='function'?m[1]:null;
}
function rememberDynamic(sprite,info,rendered,kind,units){
 if(!sprite.bitmap||(!units.length&&(gameMode()!=='original'||!useful(info.value.replace(/\x1b(?:[A-Za-z]+(?:\[[^\]\r\n]*\])?|[{}.!|><^$\\])/g,'')))))return;
 dynamicSprites.delete(sprite);dynamicSprites.set(sprite,{info:info,value:info.value,rendered:rendered,kind:kind,bitmap:sprite.bitmap,ownedBitmap:null,units:units,mode:gameMode(),requested:enabled});
 while(dynamicSprites.size>96)dynamicSprites.delete(dynamicSprites.keys().next().value);
}
function renderInitial(sprite,orig,args,info,kind){
 if(!dTextInfo(info))return orig.apply(sprite,args);
 var property=Object.getOwnPropertyDescriptor(info,'value');if(!property||!property.writable)return orig.apply(sprite,args);
 var units=[],source=info.value,rendered=resolveDynamic(source,true,units),result;
 // Only the temporary renderer view changes, even on exceptions. Preserve
 // originalValue/value used by plugin equality tests, realtime vars and saves.
 try{info.value=rendered;result=rawDynamic(function(){return orig.apply(sprite,args);});}
 finally{info.value=source;}
 rememberDynamic(sprite,info,rendered,kind,units);return result;
}
function installDynamic(){
 var screen=window.Game_Screen&&Game_Screen.prototype,picture=window.Sprite_Picture&&Sprite_Picture.prototype,custom=window.NSprite&&NSprite.prototype;
 if(screen&&typeof screen.getDTextPictureInfo==='function'&&!screen.getDTextPictureInfo._yuriLive){
  wrap(screen,'getDTextPictureInfo',function(orig,args){
   var info=orig.apply(this,args);if(dTextInfo(info)){
    pendingDText=info;Promise.resolve().then(function(){if(pendingDText===info)pendingDText=null;});
   }return info;
  });
 }
 if(!pictureRenderer&&pictureContract(picture)){
  pictureRenderer={make:picture.makeDynamicBitmap,proto:picture};
  wrap(picture,'makeDynamicBitmap',function(orig,args){if(pendingDText===this.dTextInfo)pendingDText=null;return renderInitial(this,orig,args,this.dTextInfo,'picture');});
 }
 var customSymbol=customContract(custom);
 if(!customRenderer&&customSymbol){
  customRenderer={proto:custom,symbol:customSymbol};
  wrap(custom,'makeDynamicBitmap',function(orig,args){var info=pendingDText;pendingDText=null;return renderInitial(this,orig,args,info,'custom');});
 }
}
function dynamicAttached(sprite,entry){return !!(sprite&&sprite.parent&&!sprite.destroyed&&!sprite._destroyed&&sprite.bitmap===entry.bitmap&&sprite.dTextInfo===entry.info&&entry.info.value===entry.value);}
function scratchDynamic(sprite,entry,rendered){
 if(!pictureRenderer)return null;
 // Detached render-only native bitmap generation. Never replay the battle
 // message, plugin command, sprite creation/deletion, sounds, or timers.
 // Retain the actual frame/window object and cursor. The native plugin's
 // updateFrameWindow/adjustScaleFrameWindow sizes it to the new bitmap.
 // Do not create an orphan frame on a detached renderer.
 var info=Object.assign({},entry.info,{value:rendered,windowFrame:false}),base=pictureRenderer.proto,
  ext=entry.kind==='custom'&&customRenderer?customRenderer.proto:base,scratch={dTextInfo:info,_frameWindow:null,
   DText_NRZureX:sprite.DText_NRZureX,DText_NRZureY:sprite.DText_NRZureY};
 var methods=['_processText','_processNewLine','_processCharacter','_processDrawIcon','applyTextDecoration'];
 for(var i=0;i<methods.length;i++){
  var name=methods[i],fn=(name==='_processText'||name==='_processNewLine'?base[name]:ext[name]);
  if(typeof fn!=='function'||(entry.kind==='custom'&&customRenderer&&new RegExp('(?:^|[^\\w$])'+customRenderer.symbol.replace(/\$/g,'\\$')+'(?![\\w$])').test(methodSource(fn))))return null;scratch[name]=fn;
 }
 try{rawDynamic(function(){pictureRenderer.make.call(scratch);});return scratch.bitmap||null;}
 catch(e){disposeOwnedBitmap(scratch.bitmap);throw e;}
}
function disposeOwnedBitmap(bitmap){
 // Only bitmaps constructed on the detached scratch renderer are ours.
 // Never destroy a game's original bitmap or a matching shared ImageManager
 // texture. MV Bitmap has no public destroy(); release our existing private
 // BaseTexture when present, without invoking a lazy texture getter.
 if(!bitmap)return;
 try{if(typeof bitmap.destroy==='function')bitmap.destroy();else if(bitmap._baseTexture&&typeof bitmap._baseTexture.destroy==='function')bitmap._baseTexture.destroy();}catch(_){}
}
function refreshDynamic(){
 dynamicSprites.forEach(function(entry,sprite){
  if(!dynamicAttached(sprite,entry)){dynamicSprites.delete(sprite);return;}
  if(sprite.visible===false)return;
  try{
   var mode=gameMode(),request=mode!=='original'&&enabled&&(!entry.requested||entry.mode!==mode);
   var units=[],rendered=resolveDynamic(entry.value,request,units);entry.mode=mode;if(request)entry.requested=true;
   if(rendered===entry.rendered){if(gameMode()!=='original')entry.units=units;return;}
   var bitmap=scratchDynamic(sprite,entry,rendered);
   if(!bitmap)return;
   if(!dynamicAttached(sprite,entry)){disposeOwnedBitmap(bitmap);return;}
   var prior=entry.bitmap,owned=entry.ownedBitmap===prior;
   try{sprite.bitmap=bitmap;}catch(e){if(sprite.bitmap!==bitmap)disposeOwnedBitmap(bitmap);throw e;}
   if(sprite.bitmap!==bitmap){disposeOwnedBitmap(bitmap);return;}
   entry.bitmap=bitmap;entry.ownedBitmap=bitmap;entry.rendered=rendered;entry.units=units;
   if(owned&&prior!==bitmap)disposeOwnedBitmap(prior);
  }catch(_){} // original sprite/bitmap remains intact on missing renderer
 });
}
function scheduleDynamicRefresh(){
 if(dynamicRefresh||!dynamicSprites.size)return;dynamicRefresh=true;
 Promise.resolve().then(function(){dynamicRefresh=false;refreshDynamic();});
}
function install(){
 if(!window.Game_Interpreter||!window.Window_Base||!window.Game_Message)return false;
 installDynamic();
 [101,102,105].forEach(function(kind){wrap(Game_Interpreter.prototype,'command'+kind,function(orig,args){
   try{if(enabled&&window.$gameMessage&&!$gameMessage.isBusy()&&wait(this,collect(this,kind)))return false;}catch(_){}
   return executeOriginal(this,kind,orig,args);
 });});
 wrap(Game_Message.prototype,'clear',function(orig,args){activeTexts=[];activeChoices=[];activeSpeaker='';refreshPending=false;return orig.apply(this,args);});
 wrap(Game_Message.prototype,'add',function(orig,args){
  var a=Array.prototype.slice.call(args),t=a[0],position=executing&&executing.pos<executing.texts.length?executing.pos++:-1,source=position>=0?executing.texts[position]:t,covered=position>=0&&executing.covered[position],resolved=covered;
  if(gameMode()!=='original'&&manual.has(source)){a[0]=preserveDecoration(t,source,manual.get(source));resolved=true;}
  else if(gameMode()==='translated'&&!covered){var tr=known(source);if(tr!==null){a[0]=preserveDecoration(t,source,tr);resolved=true;}else if(enabled&&useful(source))enqueue(source,true);}
  // The cached or block result is already translated; the nested saved
  // message hook must not look up that translated value a second time.
  var index=this._texts?this._texts.length:0,r=gameMode()==='translated'&&resolved?renderResolved(this,orig,a):orig.apply(this,a);
  activeTexts[index]=source;remember(source,this._texts&&this._texts.length>index&&this._texts[index]!==source?this._texts[index]:exact(source));return r;
 });
 wrap(Game_Message.prototype,'setChoices',function(orig,args){
  var a=Array.prototype.slice.call(args);activeChoices=executing&&executing.choices?executing.choices.slice():(a[0]||[]).slice();
  if(gameMode()!=='original')a[0]=(a[0]||[]).map(function(t,i){var key=activeChoices[i];if(manual.has(key))return manual.get(key);if(gameMode()==='translated'){var value=known(key);if(value!==null)return value;if(assist&&assist.translate)return assist.translate(t,false);}return t;});
  var r=gameMode()==='translated'?renderResolved(this,orig,a):orig.apply(this,a);activeChoices.forEach(function(t,i){var displayed=this._choices&&this._choices[i];remember(t,displayed===t?exact(t):displayed);},this);return r;
 });
 wrap(Game_Message.prototype,'setSpeakerName',function(orig,args){
  var a=Array.prototype.slice.call(args),t=executing&&executing.speaker?executing.speaker:a[0];activeSpeaker=t;
  if(gameMode()!=='original'&&manual.has(t))a[0]=manual.get(t);
  else if(gameMode()==='translated'){var tr=known(t);if(tr!==null)a[0]=tr;else if(enabled&&useful(t))enqueue(t,true);}
  var r=orig.apply(this,a);remember(t,a[0]===t?exact(t):a[0]);return r;
 });
 if(window.Window_Message){wrap(Window_Message.prototype,'startMessage',function(orig,args){substitute();return orig.apply(this,args);});wrap(Window_Message.prototype,'update',function(orig,args){var result=orig.apply(this,args);try{refreshCurrent(this);}catch(_){}return result;});}
 if(window.Window_ChoiceList)wrap(Window_ChoiceList.prototype,'start',function(orig,args){substitute();return orig.apply(this,args);});
 if(window.Window_ScrollText)wrap(Window_ScrollText.prototype,'startMessage',function(orig,args){substitute();return orig.apply(this,args);});
 if(window.Bitmap)wrap(Bitmap.prototype,'drawText',function(orig,args){
  var t=args[0];if(assist&&assist.isRawRender&&assist.isRawRender()||typeof t!=='string'||glyph(t)||gameMode()!=='translated')return orig.apply(this,args);
  var tr=displayKnown(t);if(tr!==null){var a=Array.prototype.slice.call(args);a[0]=tr;return renderResolved(this,orig,a);}
  if(enabled&&useful(t)){remember(t,exact(t));enqueue(t,false);}return orig.apply(this,args);
 });
 ['drawText','drawTextEx'].forEach(function(name){wrap(Window_Base.prototype,name,function(orig,args){
  if(assist&&assist.isRawRender&&assist.isRawRender())return orig.apply(this,args);
  var a=Array.prototype.slice.call(args),t=a[0];if(gameMode()==='translated'&&typeof t==='string'){var tr=displayKnown(t);if(tr!==null){a[0]=tr;return renderResolved(this,orig,a);}else if(enabled&&useful(t)&&!isMessage(this)){windows.add(this);enqueue(t,false);}}
  return orig.apply(this,a);
 });});
 return true;
}
function setEnabled(on){
 generation++;queue.forEach(function(q){q.resolve(q.text);});queue.clear();windows.clear();cooldown.clear();running=false;clearTimeout(timer);timer=0;enabled=!!on;
 if(enabled){assist=window.TsumigeyaAssist||assist;if(assist&&assist.enableTranslation)assist.enableTranslation('translated');install();dynamicSprites.forEach(function(entry){entry.requested=false;});scheduleDynamicRefresh();hud('Dịch trực tiếp đã bật',false);}
 else hud('',false);
}
function status(){
 var gm=window.$gameMessage,tx=gm&&Array.isArray(gm._texts)?gm._texts:[],src=activeTexts.length===tx.length?activeTexts:tx;
 var block=exact(src.join('\n')),lines=typeof block==='string'?block.split('\n'):[];
 var total=0,saved=0,applied=0;
 src.forEach(function(t,i){if(!useful(t))return;total++;var v=exact(t);
  if(v===null&&lines.length===src.length)v=lines[i];
  if(v!==null){saved++;if(tx[i]===v)applied++;}
  else if(known(t)!==null&&tx[i]===t){saved++;applied++;}
 });
 if(gameMode()!=='original'){
  var counted=new Set();dynamicSprites.forEach(function(entry,sprite){if(!dynamicAttached(sprite,entry)||sprite.visible===false)return;
   entry.units.forEach(function(unit){if(counted.has(unit.source))return;counted.add(unit.source);total++;if(unit.known){saved++;if(unit.applied)applied++;}});
  });
 }
 return {live:enabled,mode:gameMode(),pending:queue.size,lines:total,saved:saved,applied:applied};
}
window.__YuriLive={setEnabled:setEnabled,isEnabled:function(){return enabled;},enqueue:enqueue,editingEntries:editable,applyManual:applyManual,dictionaryChanged:dictionaryChanged,status:status};
if(assist&&assist.options&&assist.options.liveTranslation)setEnabled(true);
var tries=0,interval=setInterval(function(){if(install()){clearInterval(interval);dictionaryChanged();}else if(++tries>300)clearInterval(interval);},100);
}
// The early head bridge runs these callbacks after all game plugins,
 // in the registration order (saved dictionary before live translation).
if(typeof window.__YuriAfterMvPlugins==='function')window.__YuriAfterMvPlugins(boot);
else boot();
})();
