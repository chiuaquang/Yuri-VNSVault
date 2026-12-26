/*
 * Yuri VNSVault live MV/MZ translation.
 * Interpreter wait/render-refresh approach adapted from TrRPG 2.2.0 (MIT,
 * copyright 2026 Dex Bill, github.com/chiuaquang/TrRPG).
 * All provider calls go through the token-protected Android local bridge.
 */
(function(){
'use strict';
if(window.__YuriLive)return;
var assist=window.TsumigeyaAssist, enabled=false, generation=0, running=false, timer=0;
var queue=new Map(),cooldown=new Map(),windows=new Set(),localCache=new Map(),localTargets=new Set(),lastBlock=[],waitLimit=8000,overlay=null;
function hud(text,keep){
 if(typeof document==='undefined'||!document.body)return;
 if(!overlay){overlay=document.createElement('div');overlay.id='yuri-live-status';overlay.style.cssText='position:fixed;z-index:2147483000;top:6px;left:50%;transform:translateX(-50%);max-width:92vw;color:white;background:rgba(45,30,50,.90);border:1px solid #db5985;border-radius:9px;padding:6px 10px;font:14px sans-serif;white-space:pre-wrap;text-align:center;pointer-events:none;display:none';document.body.appendChild(overlay);}
 overlay.textContent=text;overlay.style.display=text?'block':'none';clearTimeout(overlay._timer);
 if(text&&!keep)overlay._timer=setTimeout(function(){overlay.style.display='none';},3200);
}
function known(t){if(localCache.has(t))return localCache.get(t);if(localTargets.has(t))return t;return assist&&assist.knownText?assist.knownText(t):null;}
function useful(t){return typeof t==='string'&&t.length>=2&&t.length<=4096&&/\p{L}/u.test(t.replace(/\\[A-Za-z]+(?:\[[^\]]*\])?|\{[^}]+\}|\[[^\]]+\]/g,''))&&!/^\s*(?:\/\/|#)/.test(t)&&!/^\S*[_$-]\S*$/.test(t)&&!(/\.(?:png|jpg|ogg|wav|json|js)$/i.test(t));}
function schedule(){
 if(!enabled||running||timer||!queue.size)return;
 timer=setTimeout(function(){timer=0;pump();},90);
}
function enqueue(t,urgent){
 if(!enabled||!useful(t)||known(t)!==null)return Promise.resolve(known(t)||t);
 if(cooldown.has(t)&&Date.now()-cooldown.get(t)<30000)return Promise.resolve(t);
 if(queue.has(t)){var old=queue.get(t);if(urgent)old.urgent=true;return old.promise;}
 if(queue.size>=48)return Promise.resolve(t);
 var resolve,promise=new Promise(function(r){resolve=r;});
 queue.set(t,{text:t,urgent:urgent,promise:promise,resolve:resolve,inflight:false});schedule();return promise;
}
function refreshWindows(){
 var copy=Array.from(windows);windows.clear();
 copy.forEach(function(w){try{if(w&&w.visible&&w.refresh&&!isMessage(w))w.refresh();}catch(_){}});
}
function isMessage(w){return (window.Window_Message&&w instanceof Window_Message)||(window.Window_ChoiceList&&w instanceof Window_ChoiceList)||(window.Window_ScrollText&&w instanceof Window_ScrollText);}
function pump(){
 if(!enabled||running)return;
 var items=Array.from(queue.values()).filter(function(x){return !x.inflight;});items.sort(function(a,b){return Number(b.urgent)-Number(a.urgent);});items=items.slice(0,8);
 if(!items.length)return;
 running=true;var ticket=generation;items.forEach(function(x){x.inflight=true;});
 fetch('/__yuri_assist__/live',{method:'POST',headers:{'Content-Type':'application/json','X-Tsumigeya-Token':window.__TSUMIGEYA_TOKEN__},body:JSON.stringify({texts:items.map(function(x){return x.text;})})}).then(function(r){
  if(!r.ok)throw new Error('HTTP '+r.status);return r.json();
 }).then(function(data){
  if(ticket!==generation)return;var found=data.translations||{};
  Object.keys(found).forEach(function(key){if(typeof found[key]==="string"){localCache.set(key,found[key]);localTargets.add(found[key]);}});if(assist&&assist.mergeDictionary)assist.mergeDictionary(found);
  items.forEach(function(item){if(!Object.prototype.hasOwnProperty.call(found,item.text))cooldown.set(item.text,Date.now());item.resolve(found[item.text]||item.text);queue.delete(item.text);});
  if(data.enabled===false){enabled=false;hud(data.error||'Dịch trực tiếp đã dừng',false);}
  else if(data.error)hud(data.error,false);
  else if(lastBlock.length&&lastBlock.some(function(t){return Object.prototype.hasOwnProperty.call(found,t);})){
    try{if(window.$gameMessage&&$gameMessage.isBusy()&&$gameMessage._texts&&lastBlock.some(function(t){return $gameMessage._texts.indexOf(t)>=0;}))hud(lastBlock.map(function(t){return known(t)||t;}).join('\n'),false);else hud('',false);}catch(_){}
  }
  refreshWindows();
 }).catch(function(e){if(ticket===generation){items.forEach(function(item){cooldown.set(item.text,Date.now());queue.delete(item.text);item.resolve(item.text);});hud('Lỗi dịch trực tiếp: '+e.message,false);}}).finally(function(){if(ticket===generation){running=false;schedule();}});
}
function skip(){try{return (window.Input&&(Input.isTriggered('ok')||Input.isTriggered('cancel')))||(window.TouchInput&&TouchInput.isTriggered());}catch(_){return false;}}
function wait(it,texts){
 if(!enabled)return false;
 var st=it._yuriLiveWait;
 if(st&&st.index===it._index&&st.list===it._list){
   if(st.done||Date.now()-st.at>=waitLimit||(Date.now()-st.at>400&&skip())){it._yuriLiveWait=null;if(!st.done)hud('',false);return false;}return true;
 }
 var missing=texts.filter(function(t){return useful(t)&&known(t)===null&&(!cooldown.has(t)||Date.now()-cooldown.get(t)>=30000);});
 if(!missing.length)return false;
 st={index:it._index,list:it._list,at:Date.now(),done:false};it._yuriLiveWait=st;
 lastBlock=texts.filter(function(t){return typeof t==='string';});hud('Đang dịch trực tiếp… (chạm để bỏ qua)',true);
 Promise.all(Array.from(new Set(missing)).slice(0,12).map(function(t){return enqueue(t,true);})).then(function(){st.done=true;hud('',false);});
 return true;
}
function wrap(proto,name,handler){if(!proto||typeof proto[name]!=='function'||proto[name]._yuriLive)return;var original=proto[name];var fn=function(){return handler.call(this,original,arguments);};fn._yuriLive=true;proto[name]=fn;}
function collect(it,kind){
 var list=it._list||[],idx=it._index,first=list[idx]||{},p=first.parameters||[],out=[],j=idx+1;
 if(kind===102)return p[0]||[];
 if(kind===101&&typeof p[4]==='string')out.push(p[4]);
 var code=kind===105?405:401;
 while(list[j]&&list[j].code===code){if(list[j].parameters)out.push(list[j].parameters[0]);j++;}
 if(kind===101&&list[j]&&list[j].code===102)out=out.concat(list[j].parameters[0]||[]);
 return out;
}
function substitute(){
 if(!enabled||!window.$gameMessage)return;
 try{var tx=$gameMessage._texts||[];for(var i=0;i<tx.length;i++){var tr=known(tx[i]);if(tr!==null)tx[i]=tr;}var ch=$gameMessage._choices||[];for(var j=0;j<ch.length;j++){var c=known(ch[j]);if(c!==null)ch[j]=c;}}catch(_){}
}
function install(){
 if(!window.Game_Interpreter||!window.Window_Base||!window.Game_Message)return false;
 [101,102,105].forEach(function(kind){wrap(Game_Interpreter.prototype,'command'+kind,function(orig,args){
   try{if(enabled&&window.$gameMessage&&!$gameMessage.isBusy()&&wait(this,collect(this,kind)))return false;}catch(_){}
   return orig.apply(this,args);
 });});
 wrap(Game_Message.prototype,'add',function(orig,args){var a=Array.prototype.slice.call(args),t=a[0];if(enabled){var tr=known(t);if(tr!==null)a[0]=tr;else if(useful(t))enqueue(t,true);}return orig.apply(this,a);});
 wrap(Game_Message.prototype,'setSpeakerName',function(orig,args){var a=Array.prototype.slice.call(args);if(enabled){var t=a[0],tr=known(t);if(tr!==null)a[0]=tr;else if(useful(t))enqueue(t,true);}return orig.apply(this,a);});
 if(window.Window_Message)wrap(Window_Message.prototype,'startMessage',function(orig,args){substitute();return orig.apply(this,args);});
 if(window.Window_ChoiceList)wrap(Window_ChoiceList.prototype,'start',function(orig,args){substitute();return orig.apply(this,args);});
 if(window.Window_ScrollText)wrap(Window_ScrollText.prototype,'startMessage',function(orig,args){substitute();return orig.apply(this,args);});
 ['drawText','drawTextEx'].forEach(function(name){wrap(Window_Base.prototype,name,function(orig,args){
  var a=Array.prototype.slice.call(args),t=a[0];if(enabled&&typeof t==='string'){var tr=known(t);if(tr!==null)a[0]=tr;else if(useful(t)&&!isMessage(this)){windows.add(this);enqueue(t,false);}}
  return orig.apply(this,a);
 });});
 return true;
}
function setEnabled(on){
 generation++;queue.forEach(function(q){q.resolve(q.text);});queue.clear();windows.clear();cooldown.clear();running=false;clearTimeout(timer);timer=0;enabled=!!on;
 if(enabled){assist=window.TsumigeyaAssist||assist;if(assist&&assist.enableTranslation)assist.enableTranslation('translated');install();hud('Dịch trực tiếp đã bật',false);}
 else hud('',false);
}
window.__YuriLive={setEnabled:setEnabled,isEnabled:function(){return enabled;},enqueue:enqueue};
if(assist&&assist.options&&assist.options.liveTranslation)setEnabled(true);
var tries=0,interval=setInterval(function(){if(install()||++tries>300)clearInterval(interval);},100);
})();
