(function(){'use strict';
function boot(){if(window.TsumigeyaAssist)return;const base='/__yuri_assist__/';const assist=window.TsumigeyaAssist={base:base,errors:[],options:{},version:1};assist.read=function(n){const x=new XMLHttpRequest();x.open('GET',base+n,false);x.send();if(x.status!==200)throw Error('Không thể đọc '+n);return JSON.parse(x.responseText)};
function load(n){const x=new XMLHttpRequest();x.open('GET',base+n,false);x.send();if(x.status!==200)throw Error('Không thể tải '+n);const s=document.createElement('script');s.textContent=x.responseText;document.head.appendChild(s)};
const sent=new Set(),pending=new Set();let captureSending=false;
function pumpCapture(){
 if(captureSending||!pending.size)return;captureSending=true;
 const block=Array.from(pending).slice(0,100);
 fetch('/__lx__/capture',{method:'POST',headers:{'Content-Type':'application/json','X-Tsumigeya-Token':window.__TSUMIGEYA_TOKEN__},body:JSON.stringify({texts:block})})
  .then(r=>{if(!r.ok)throw Error('capture');block.forEach(t=>{pending.delete(t);sent.add(t);});while(sent.size>10000)sent.delete(sent.values().next().value);return true;})
  .catch(()=>{block.forEach(t=>pending.delete(t));return false;})
  .then(ok=>{captureSending=false;if(ok)pumpCapture();});
}
window.TsumigeyaIOSBridge={syncMissing:function(lines,cb){
 // Only captures, no full-dictionary download. The revision poll is the
 // single source of saved translations. Keep at most 5000 pending rows.
 for(const t of lines){if(typeof t==="string"&&t.length<=4096&&!sent.has(t)&&pending.size<5000)pending.add(t);}
 pumpCapture();if(cb)cb(null);
}};
assist.enableTranslation=function(mode){try{
 // When already installed, only change the mode. Never synchronously
 // download a large saved dictionary on the game/render thread.
 if(assist.translate&&assist.setDisplayMode){assist.setDisplayMode(mode||assist.options.displayMode||'translated');return true;}
 const options=assist.read('config.json');
 if(assist.options.sourceLanguage&&options.sourceLanguage!==assist.options.sourceLanguage||assist.options.targetLanguage&&options.targetLanguage!==assist.options.targetLanguage)return false;
 assist.options=options;
 if(window.__YuriTyranoAppearance)window.__YuriTyranoAppearance.apply(options);
 const e=options.engine;if(e!=='TyranoScript'&&!e.startsWith('RPG Maker M'))return false;
 const alreadyLoaded=!!assist.translate;
 if(!alreadyLoaded){load(e==='TyranoScript'?'tyrano-translation.js':'translation.js');}
 if(!assist.translate)return false;
 // The translation module reads the initial saved dictionary itself.

 if(assist.setDisplayMode)assist.setDisplayMode(mode||options.displayMode||'translated');
 return true;
 }catch(e){assist.errors.push(String(e));return false;}
};
// Appearance is independent of translation. The first appearance-only
// change may install the same native hooks in original-language mode.
assist.applyMvAppearance=function(next){
 if(!next||!String(assist.options.engine||'').startsWith('RPG Maker M'))return false;
 if(!assist.translate&&!assist.enableTranslation(next.translation||next.liveTranslation?next.displayMode||'translated':'original'))return false;
 return !!(assist.setMvAppearance&&assist.setMvAppearance(next));
};
// Small revision poll; pull the full translation dictionary only when it changes.
let revision=null,refreshing=false,lastEnabled=null,lastMode=null;
setInterval(function(){if(refreshing||(assist.options.engine!=='TyranoScript'&&!String(assist.options.engine||'').startsWith('RPG Maker M')))return;refreshing=true;
 fetch(base+'dictionary-state.json',{cache:'no-store'}).then(r=>{if(r.ok===false)throw Error('Trạng thái bản dịch lỗi');return r.json()}).then(st=>{
  if(assist.options.sourceLanguage&&st.sourceLanguage&&st.sourceLanguage!==assist.options.sourceLanguage||assist.options.targetLanguage&&st.targetLanguage&&st.targetLanguage!==assist.options.targetLanguage)return;
  const mode=st.displayMode||assist.options.displayMode||'translated';
  if(!st.enabled){if(lastEnabled!==false&&assist.setDisplayMode)assist.setDisplayMode('original');lastEnabled=false;lastMode=null;return;}
  // A completed batch or restored dictionary also enables saved translation;
  // do not require an auto-translation job to still be running.
  if(!assist.translate&&!assist.enableTranslation(mode))return;
  if((lastEnabled!==true||lastMode!==mode)&&assist.setDisplayMode)assist.setDisplayMode(mode);
  lastEnabled=true;lastMode=mode;
  if(st.revision===revision)return;
  return fetch(base+'translations.json',{cache:'no-store'}).then(r=>{if(r.ok===false)throw Error('Đọc từ điển lỗi');return r.json()}).then(next=>{if(next&&typeof next==='object'&&!Array.isArray(next)&&assist.replaceDictionary){assist.replaceDictionary(next);revision=st.revision;}});
 }).catch(()=>{}).finally(()=>refreshing=false);
},2500);
try{assist.options=assist.read('config.json');const e=assist.options.engine;if(e==='TyranoScript')load('tyrano-appearance.js');if(assist.options.translation||assist.options.liveTranslation||assist.options.selectedFont||(String(e).startsWith('RPG Maker M')&&assist.options.fontSizeExplicit))assist.enableTranslation(assist.options.translation||assist.options.liveTranslation?assist.options.displayMode||"translated":"original");if(e==='TyranoScript'){if(assist.options.cheats){load('tyrano-cheats.js');load('tyrano-panel.js')}}else if(e==='HTML5'){if(assist.options.cheats){load('web-cheats.js');load('web-panel.js')}}else{if(assist.options.cheats){load('cheats.js');load('panel.js')}}}catch(e){assist.errors.push(String(e));console.warn('[Yuri]',e)}
}
// The early head bridge runs these callbacks after all game plugins,
 // in the registration order (saved dictionary before live translation).
if(typeof window.__YuriAfterMvPlugins==='function')window.__YuriAfterMvPlugins(boot);
else boot();
})();
