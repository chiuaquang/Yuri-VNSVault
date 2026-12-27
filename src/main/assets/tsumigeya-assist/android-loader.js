(function(){'use strict';if(window.TsumigeyaAssist)return;const base='/__yuri_assist__/';const assist=window.TsumigeyaAssist={base:base,errors:[],options:{},version:1};assist.read=function(n){const x=new XMLHttpRequest();x.open('GET',base+n,false);x.send();if(x.status!==200)throw Error('Không thể đọc '+n);return JSON.parse(x.responseText)};
function load(n){const x=new XMLHttpRequest();x.open('GET',base+n,false);x.send();if(x.status!==200)throw Error('Không thể tải '+n);const s=document.createElement('script');s.textContent=x.responseText;document.head.appendChild(s)};
const sent=new Set(),sending=new Set();
window.TsumigeyaIOSBridge={syncMissing:function(lines,cb){
 const todo=Array.from(new Set(lines)).filter(t=>typeof t==="string"&&t.length<=4096&&!sent.has(t)&&!sending.has(t));
 const uploads=[];
 for(let i=0;i<todo.length;i+=100){const block=todo.slice(i,i+100);block.forEach(t=>sending.add(t));uploads.push(fetch('/__lx__/capture',{method:'POST',headers:{'Content-Type':'application/json','X-Tsumigeya-Token':window.__TSUMIGEYA_TOKEN__},body:JSON.stringify({texts:block})}).then(r=>{if(r.ok)block.forEach(t=>sent.add(t));}).catch(()=>{}).finally(()=>block.forEach(t=>sending.delete(t))));}
 Promise.all(uploads).then(()=>fetch(base+'translations.json')).then(r=>r.json()).then(cb||function(){}).catch(()=>{});
}};
assist.enableTranslation=function(mode){try{
 const options=assist.read('config.json');
 if(assist.options.sourceLanguage&&options.sourceLanguage!==assist.options.sourceLanguage||assist.options.targetLanguage&&options.targetLanguage!==assist.options.targetLanguage)return false;
 assist.options=options;
 const e=options.engine;if(e!=='TyranoScript'&&!e.startsWith('RPG Maker M'))return false;
 const alreadyLoaded=!!assist.translate;
 if(!alreadyLoaded){load(e==='TyranoScript'?'tyrano-translation.js':'translation.js');}
 if(!assist.translate)return false;
 // The translation module reads the initial saved dictionary itself.
 if(alreadyLoaded&&assist.replaceDictionary)assist.replaceDictionary(assist.read('translations.json'));
 if(assist.setDisplayMode)assist.setDisplayMode(mode||options.displayMode||'translated');
 return true;
 }catch(e){assist.errors.push(String(e));return false;}
};
// Small revision poll; pull the full translation dictionary only when it changes.
let revision=null,refreshing=false,lastEnabled=null,lastMode=null;
setInterval(function(){if(refreshing||!String(assist.options.engine||'').startsWith('RPG Maker M'))return;refreshing=true;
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
try{assist.options=assist.read('config.json');const e=assist.options.engine;if(assist.options.translation||assist.options.liveTranslation)assist.enableTranslation(assist.options.displayMode||"translated");if(e==='TyranoScript'){if(assist.options.cheats){load('tyrano-cheats.js');load('tyrano-panel.js')}}else if(e==='HTML5'){if(assist.options.cheats){load('web-cheats.js');load('web-panel.js')}}else{if(assist.options.cheats){load('cheats.js');load('panel.js')}}}catch(e){assist.errors.push(String(e));console.warn('[Yuri]',e)}
})();
